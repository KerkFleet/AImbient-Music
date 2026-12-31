package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.DirectorSettings;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirector;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.FlaggedTrackIndex;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.generation.LastSelectLibrary;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Render-thread bound: library scans after a save must not stall the picker,
 * and calling-thread track-start work stays under 5 ms on the test machine.
 */
class LibraryScanPickerLockTest {

    private static final long SEED = 13_016L;
    private static final long MAX_CALL_NANOS = 5_000_000L;
    private static final int WARMUP_SELECTS = 80;
    private static final int FIXTURE_TRACKS = 12;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Picker select does not block on an in-progress library scan")
    void pickerDoesNotBlockOnInProgressScan() throws Exception {
        Harness harness = Harness.open(tempDir);
        ExecutorService scanThread = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "aimbient-test-library-scan");
            thread.setDaemon(true);
            return thread;
        });
        try {
            writeFixtures(harness.tracks, FIXTURE_TRACKS);
            harness.local.scanNow();
            harness.library.start();
            TrackRequest request = ambientRequest();
            warmUp(harness.library, request);

            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            harness.local.holdNextScanForTest(entered, release);
            writeGeneratedFixture(harness.tracks, "generated-hold");
            Future<?> scan = scanThread.submit(harness.local::scanNow);
            assertTrue(entered.await(5L, TimeUnit.SECONDS), "scan should start");

            long started = System.nanoTime();
            Optional<LibraryTrack> selected = harness.library.select(request);
            long elapsed = System.nanoTime() - started;

            assertTrue(selected.isPresent(), "picker should still see the last swapped index");
            assertTrue(
                    elapsed < MAX_CALL_NANOS,
                    "picker waited on the in-progress scan for " + elapsed + " ns on " + machine());
            assertTrue(harness.local.findTrack("generated-hold").isEmpty(),
                    "held scan must not swap the new track in yet");

            release.countDown();
            scan.get(5L, TimeUnit.SECONDS);
            assertTrue(harness.local.findTrack("generated-hold").isPresent());
        } finally {
            scanThread.shutdownNow();
            harness.close();
        }
    }

    @Test
    @DisplayName("Track-start calling-thread work stays under 5 ms, including after a generated save")
    void trackStartCallingThreadWorkStaysUnderFiveMillis() throws Exception {
        Harness harness = Harness.open(tempDir);
        try {
            writeFixtures(harness.tracks, FIXTURE_TRACKS);
            harness.local.scanNow();
            harness.library.start();
            TrackRequest request = ambientRequest();
            warmUp(harness.library, request);

            String machine = machine();
            System.out.println("library scan picker harness machine: " + machine);

            TimingDirector director = TimingDirector.start(harness.library);
            List<Long> samples = new ArrayList<>();
            samples.addAll(director.measureUntilPlaying());
            assertFalse(director.audio.plays.isEmpty(), "warmup should start a saved track");

            writeGeneratedFixture(harness.tracks, "generated-save");
            harness.local.scanNow();
            harness.library.refreshLocalDigests();
            assertTrue(harness.local.findTrack("generated-save").isPresent());

            director.finishCurrentAndRestart();
            samples.addAll(director.measureUntilPlaying());
            samples.add(measureSelect(harness.library, request));

            long max = 0L;
            for (long sample : samples) {
                max = Math.max(max, sample);
                assertTrue(
                        sample < MAX_CALL_NANOS,
                        "calling-thread call took " + sample + " ns on " + machine);
            }
            System.out.println("library scan picker harness max calling-thread ns: " + max
                    + " machine: " + machine);
        } finally {
            harness.close();
        }
    }

    @Test
    @DisplayName("Flag exclusion still skips a flagged track after an off-lock scan")
    void flagExclusionSurvivesOffLockScan() throws Exception {
        Harness harness = Harness.open(tempDir);
        try {
            writeTagged(harness.tracks, "forest-a.ogg", 11, "minecraft:forest", "forest");
            writeTagged(harness.tracks, "forest-b.ogg", 22, "minecraft:forest", "forest");
            harness.local.scanNow();
            harness.library.start();
            writeGeneratedFixture(harness.tracks, "forest-generated");
            harness.local.scanNow();
            harness.library.refreshLocalDigests();

            FlaggedTrackIndex flags = new FlaggedTrackIndex();
            flags.flag("forest-a", harness.library.sha256Of("forest-a").orElse(""));
            harness.library.setFlaggedTracks(flags);

            TrackRequest forest = forestRequest();
            for (int i = 0; i < 12; i++) {
                LibraryTrack selected = harness.library.select(forest).orElseThrow();
                assertEquals("forest-b", selected.id());
            }
            assertFalse(harness.library.lastSelectAllMatchingFlagged());
        } finally {
            harness.close();
        }
    }

    private static void warmUp(CompositeTrackLibrary library, TrackRequest request) {
        for (int i = 0; i < WARMUP_SELECTS; i++) {
            library.select(request);
        }
    }

    private static long measureSelect(CompositeTrackLibrary library, TrackRequest request) {
        long started = System.nanoTime();
        library.select(request);
        return System.nanoTime() - started;
    }

    private static String machine() {
        return System.getProperty("os.name")
                + " "
                + System.getProperty("os.arch")
                + " cpus="
                + Runtime.getRuntime().availableProcessors()
                + " java="
                + System.getProperty("java.version");
    }

    private static void writeFixtures(Path tracks, int count) throws Exception {
        Files.createDirectories(tracks);
        for (int i = 0; i < count; i++) {
            SyntheticOgg.write(tracks.resolve("fixture-" + i + ".ogg"), 100_000L, 8 + i);
        }
    }

    private static void writeGeneratedFixture(Path tracks, String id) throws Exception {
        writeTagged(tracks, id + ".ogg", 40, "minecraft:plains", "plains");
    }

    private static void writeTagged(
            Path tracks, String fileName, int padding, String biomeId, String biomeTag)
            throws Exception {
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve(fileName), 100_000L, padding);
        String base = fileName.substring(0, fileName.length() - 4);
        Files.writeString(tracks.resolve(base + ".json"), """
                {
                  "dimension": "overworld",
                  "biomeId": "%s",
                  "biomeTags": ["%s"],
                  "underground": false,
                  "timeOfDay": "day",
                  "weather": "clear",
                  "activity": "exploring",
                  "inCombat": false,
                  "nearBoss": false,
                  "structureId": null
                }
                """.formatted(biomeId, biomeTag), StandardCharsets.UTF_8);
    }

    private static TrackRequest ambientRequest() {
        return new TrackRequest(plainsContext(), TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static TrackRequest forestRequest() {
        return new TrackRequest(forestContext(), TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static ContextFingerprint plainsContext() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:plains",
                Set.of("plains"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    private static ContextFingerprint forestContext() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    private static ContextSnapshot plainsSnapshot() {
        return new ContextSnapshot(
                "session-1",
                "overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                64,
                15,
                true,
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                20.0f,
                -1L,
                -1L,
                0,
                Double.POSITIVE_INFINITY,
                false,
                false,
                List.of(),
                true,
                false);
    }

    private static final class Harness implements AutoCloseable {
        final Path tracks;
        final LocalTrackLibrary local;
        final RemoteHttpTransport transport;
        final FreePackTrackCache freePack;
        final SessionTrackCache session;
        final CompositeTrackLibrary library;

        private Harness(
                Path tracks,
                LocalTrackLibrary local,
                RemoteHttpTransport transport,
                FreePackTrackCache freePack,
                SessionTrackCache session,
                CompositeTrackLibrary library) {
            this.tracks = tracks;
            this.local = local;
            this.transport = transport;
            this.freePack = freePack;
            this.session = session;
            this.library = library;
        }

        static Harness open(Path configDir) throws Exception {
            Path root = configDir.resolve("aimbient-music");
            Path tracks = root.resolve("tracks");
            Files.createDirectories(tracks);
            Clock clock = Clock.fixed(Instant.parse("2026-12-31T00:00:00Z"), ZoneOffset.UTC);
            LocalTrackLibrary local = new LocalTrackLibrary(
                    tracks, 500L * 1024L * 1024L, clock, false, new Random(SEED));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FreePackTrackCache freePack = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(configDir), 250, clock);
            SessionTrackCache session = new SessionTrackCache(
                    SessionTrackCache.cacheDirectory(configDir), 200, clock);
            CompositeTrackLibrary library = new CompositeTrackLibrary(
                    local, freePack, session, transport, new Random(SEED));
            return new Harness(tracks, local, transport, freePack, session, library);
        }

        @Override
        public void close() {
            session.endSession();
            freePack.endSession();
            local.close();
            transport.close();
        }
    }

    private static final class TimingDirector {
        final MutableClock clock = new MutableClock(0L);
        final FakeAudio audio = new FakeAudio();
        final MusicDirector director;
        final ContextSnapshot snapshot = plainsSnapshot();

        private TimingDirector(CompositeTrackLibrary library) {
            LastSelectLibrary lastSelect = new LastSelectLibrary(library);
            this.director = new MusicDirector(
                    clock,
                    new Random(SEED),
                    lastSelect,
                    audio,
                    new NoGeneration(),
                    DirectorSettings.defaults().withGenerationFrequency(0));
        }

        static TimingDirector start(CompositeTrackLibrary library) {
            return new TimingDirector(library);
        }

        List<Long> measureUntilPlaying() {
            List<Long> samples = new ArrayList<>();
            samples.add(measureTick());
            for (int i = 0; i < 20 && audio.plays.isEmpty() && !director.waitingForEntryDelay(); i++) {
                clock.advance(1_000L);
                samples.add(measureTick());
            }
            if (director.waitingForEntryDelay()) {
                clock.advance(director.entryDelayDurationMillis());
                samples.add(measureTick());
            }
            return samples;
        }

        void finishCurrentAndRestart() {
            audio.finishCurrent();
            clock.advance(1_000L);
            director.onTick(snapshot);
            clock.advance(DirectorSettings.defaults().warmupMillis());
        }

        private long measureTick() {
            long started = System.nanoTime();
            director.onTick(snapshot);
            return System.nanoTime() - started;
        }
    }

    private static final class MutableClock extends Clock {
        private long millis;

        private MutableClock(long startMillis) {
            this.millis = startMillis;
        }

        void advance(long deltaMillis) {
            millis += deltaMillis;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis);
        }

        @Override
        public long millis() {
            return millis;
        }
    }

    private static final class FakeAudio implements AudioPlaybackPort {
        final List<String> plays = new ArrayList<>();
        private PlaybackListener listener;
        private String currentTrackId;

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            plays.add(track.id());
            currentTrackId = track.id();
            if (listener != null) {
                listener.onPlaybackStarted(track.id());
            }
        }

        @Override
        public void setLooping(boolean loop) {
            // Timing harness does not loop.
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            currentTrackId = null;
        }

        @Override
        public void setPaused(boolean paused) {
            // Timing harness stays unpaused.
        }

        @Override
        public void setDucked(boolean ducked) {
            // Timing harness does not duck.
        }

        @Override
        public void stopAll(FadeReason reason) {
            currentTrackId = null;
        }

        @Override
        public PlaybackSnapshot snapshot() {
            return new PlaybackSnapshot(currentTrackId != null, false, currentTrackId, 0L, 0);
        }

        @Override
        public void setListener(PlaybackListener listener) {
            this.listener = listener;
        }

        void finishCurrent() {
            if (currentTrackId == null) {
                return;
            }
            String ended = currentTrackId;
            currentTrackId = null;
            if (listener != null) {
                listener.onPlaybackEnded(
                        ended, com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason.FINISHED);
            }
        }
    }
}
