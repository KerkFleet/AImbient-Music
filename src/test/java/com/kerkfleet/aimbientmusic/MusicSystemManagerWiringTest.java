package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.concurrent.TimeUnit;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.DirectorSettings;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;

/**
 * Wiring rules for the director path. Fakes keep generation and disk off CI.
 */
class MusicSystemManagerWiringTest {

    private static final long SEED = 4L;

    @Test
    @DisplayName("PLAYING ticks are accepted and evaluated on the wired director path")
    void playingTicksAreAccepted() {
        assertTrue(MusicSystemManager.acceptsTick(MusicDirectorState.IDLE));
        assertTrue(MusicSystemManager.acceptsTick(MusicDirectorState.PLAYING));
        assertTrue(MusicSystemManager.acceptsTick(MusicDirectorState.COOLDOWN));
        assertTrue(MusicSystemManager.acceptsTick(MusicDirectorState.LOADING_OR_GENERATING));
        assertFalse(MusicSystemManager.acceptsTick(null));

        WiringHarness harness = playingAmbient();
        String first = harness.audio.currentTrackId;
        harness.manager.onTick(combatSnapshot(harness.clock.millis()));

        assertEquals(MusicDirectorState.PLAYING, harness.manager.getDirector().state());
        assertTrue(harness.audio.plays.size() >= 2);
        assertFalse(first.equals(harness.audio.currentTrackId));
        assertEquals(TransitionMode.CROSSFADE, harness.audio.lastOptions().transition());
        assertTrue(harness.audio.lastOptions().loop());
    }

    @Test
    @DisplayName("Production constructor wires default Hosted mode, not a permanent NoGeneration port")
    void productionGenerationIsNoGeneration() throws Exception {
        FakeAudio installed = new FakeAudio();
        ClientAudioPorts.install(config -> installed);
        Path configDir = Files.createTempDirectory("aimbient-hosted-wiring");
        MusicSystemManager.resetInstanceForTests();
        MusicSystemManager.overrideConfigDirectoryForTests(configDir);
        MusicSystemManager manager = MusicSystemManager.getInstance();
        try {
            assertFalse(manager.generation() instanceof NoGeneration);
            assertTrue(manager.clock() instanceof MonotonicClock);
            assertFalse(manager.library() instanceof LocalTrackLibrary);
            assertEquals(installed, manager.audio());
            assertTrue(manager.statusModeLine().contains("Hosted"));
        } finally {
            MusicSystemManager.resetInstanceForTests();
            ClientAudioPorts.reset();
        }
    }

    @Test
    @DisplayName("LOCAL_ONLY production wiring still uses NoGeneration and LocalTrackLibrary")
    void localOnlyProductionUsesNoGeneration() throws Exception {
        Path configDir = Files.createTempDirectory("aimbient-local-only-wiring");
        Files.createDirectories(configDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(configDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: local_only
                """);
        FakeAudio audio = new FakeAudio();
        MusicSystemManager manager = MusicSystemManager.startProduction(
                configDir, new MutableClock(0L), new Random(SEED), audio);
        try {
            assertTrue(manager.generation() instanceof NoGeneration);
            assertEquals(GenerationAvailability.UNAVAILABLE, manager.generation().availability());
            assertTrue(manager.productionRuntime().transport() == null);
        } finally {
            manager.shutdown();
        }
    }

    @Test
    @DisplayName("Non-default YAML player settings reach the live director")
    void yamlSettingsReachDirector() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.hasConfig(any())).thenReturn(false);
        when(config.getConfig(MusicConfigDefaults.Player.MUSIC_FREQUENCY)).thenReturn("sparse");
        when(config.getConfig(MusicConfigDefaults.Player.TRACK_LENGTH)).thenReturn("long");
        when(config.getConfig(MusicConfigDefaults.Player.GENERATION_FREQUENCY)).thenReturn(25);
        when(config.getConfig(MusicConfigDefaults.CombatDetection.GENERATION_WAIT_SECONDS)).thenReturn(3.0d);
        when(config.getConfig(MusicConfigDefaults.CombatDetection.MIN_PLAY_SECONDS)).thenReturn(30.0d);
        when(config.getConfig(MusicConfigDefaults.CombatDetection.LOOP_CAP)).thenReturn(4);
        when(config.getConfig(MusicConfigDefaults.CombatDetection.REENTRY_COOLDOWN_SECONDS)).thenReturn(50.0d);
        when(config.getConfig(MusicConfigDefaults.CombatDetection.MARATHON_SECONDS)).thenReturn(400.0d);
        when(config.getConfig(MusicConfigDefaults.CombatDetection.MARATHON_BREATHER_SECONDS)).thenReturn(130.0d);

        DirectorSettings mapped = MusicSystemManager.directorSettings(config);
        assertEquals(MusicFrequency.SPARSE, mapped.musicFrequency());
        assertEquals(TrackLengthPreference.LONG, mapped.trackLength());
        assertEquals(25, mapped.generationFrequency());
        assertEquals(3_000L, mapped.combatGenerationWaitMillis());
        assertEquals(30_000L, mapped.combatMinPlayMillis());
        assertEquals(4, mapped.combatLoopCap());
        assertEquals(50_000L, mapped.combatReentryCooldownMillis());
        assertEquals(400_000L, mapped.combatMarathonMillis());
        assertEquals(130_000L, mapped.combatMarathonBreatherMillis());

        MutableClock clock = new MutableClock(0L);
        MusicSystemManager manager = new MusicSystemManager(
                config, clock, new Random(SEED), new FakeLibrary(), new FakeAudio(), new NoGeneration());
        assertEquals(MusicFrequency.SPARSE, manager.getDirector().settings().musicFrequency());
        assertEquals(TrackLengthPreference.LONG, manager.getDirector().settings().trackLength());
        assertEquals(25, manager.getDirector().settings().generationFrequency());
        assertEquals(3_000L, manager.getDirector().settings().combatGenerationWaitMillis());
        assertEquals(30_000L, manager.getDirector().settings().combatMinPlayMillis());
        assertEquals(4, manager.getDirector().settings().combatLoopCap());

        when(config.getConfig(MusicConfigDefaults.Player.MUSIC_FREQUENCY)).thenReturn("continuous");
        manager.onTick(plains());
        assertEquals(MusicFrequency.CONTINUOUS, manager.getDirector().settings().musicFrequency());
    }

    @Test
    @DisplayName("Session end stops playback, returns to IDLE, and clears session state")
    void sessionEndResetsDirector() {
        WiringHarness harness = playingAmbient();
        assertEquals(MusicDirectorState.PLAYING, harness.manager.getDirector().state());

        harness.manager.onClientSessionEnded();

        assertEquals(MusicDirectorState.IDLE, harness.manager.getDirector().state());
        assertEquals(null, harness.manager.getDirector().settled());
        assertTrue(harness.audio.stopReasons.contains(FadeReason.SESSION_END));
    }

    @Test
    @DisplayName("Defaults are read from the classpath resource, not the source tree")
    void defaultsComeFromClasspath() throws Exception {
        Path defaults = MusicSystemManager.classpathDefaultsFile();
        assertNotNull(defaults);
        String path = defaults.toString().replace('\\', '/');
        assertFalse(path.contains("src/main/resources"), path);
        assertTrue(Files.isRegularFile(defaults), path);
        String yaml = Files.readString(defaults);
        assertTrue(yaml.contains("music_system"), "classpath defaults should contain music_system");
        assertTrue(yaml.contains("fade_in_duration: auto"));
        assertFalse(yaml.contains("disable_vanilla_music"));
    }

    @Test
    @DisplayName("ProbabilityRollStage and strategy/probability sources are gone")
    void probabilityRollStageIsRemoved() throws Exception {
        assertFalse(Files.exists(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/processing/stages/ProbabilityRollStage.java")));
        assertFalse(Files.isDirectory(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/strategy/probability")));
        String manager = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/MusicSystemManager.java"));
        assertFalse(manager.contains("ProbabilityRollStage"));
        assertTrue(manager.contains("MusicDirector"));
        assertTrue(manager.contains("NoGeneration"));
        assertTrue(manager.contains("ProductionMusicRuntime"));
    }

    @Test
    @DisplayName("Production wiring uses LocalTrackLibrary and OpenAL, and drops the old engine")
    void productionPortsAreOpenAlAndLocalLibrary() throws Exception {
        String manager = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/MusicSystemManager.java"));
        String lifecycle = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/shell/ClientModLifecycle.java"));
        String director = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/core/trigger/MusicDirector.java"));
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));

        String runtime = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/ProductionMusicRuntime.java"));
        assertTrue(manager.contains("LocalTrackLibrary"));
        assertTrue(manager.contains("ClientAudioPorts.create"));
        assertFalse(manager.contains("UnwiredTrackLibrary"));
        assertFalse(manager.contains("UnwiredAudioPlayback"));
        assertFalse(manager.contains("MinecraftAudioEngine"));
        assertFalse(manager.contains("LocalTrackFileManager"));
        assertFalse(manager.contains("loadAllTracks"));
        assertFalse(manager.contains(".properties"));
        assertFalse(manager.contains("library.select"));
        assertFalse(manager.contains("audio.play"));
        assertFalse(manager.contains("scanNow"));
        assertTrue(manager.contains("startProductionLibrary"));
        assertTrue(runtime.contains("localLibrary.start()"));
        assertTrue(manager.contains("aimbient-library-session"));
        assertTrue(manager.contains("persistLibrarySessionOnce"));

        assertTrue(lifecycle.contains("ClientAudioPlaybackFactory::create"));
        assertTrue(lifecycle.contains("ClientAudioPorts.install"));
        assertFalse(lifecycle.contains("MinecraftAudioEngine"));

        assertTrue(director.contains("library.select"));
        assertTrue(director.contains("audio.play"));
        assertTrue(director.contains("audio.stopAll(FadeReason.SESSION_END)"));

        assertTrue(events.contains("onLoggingOut"));
        assertTrue(events.contains("onLevelUnload"));
        assertTrue(events.contains("systemManager.onClientSessionEnded()"));
        assertTrue(events.contains("PlaySoundEvent"));

        assertFalse(Files.exists(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/foundation/infrastructure/MinecraftAudioEngine.java")));
        assertFalse(Files.exists(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/foundation/infrastructure/AudioEngine.java")));
        assertFalse(Files.exists(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/UnwiredAudioPlayback.java")));
        assertFalse(Files.exists(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/UnwiredTrackLibrary.java")));
    }

    @Test
    @DisplayName("Empty LocalTrackLibrary select returns empty and director ticks stay off disk scans")
    void emptyLibrarySelectMissesWithoutTickThreadScan() throws Exception {
        Path tracks = Files.createTempDirectory("aimbient-empty-library");
        LocalTrackLibrary library = new LocalTrackLibrary(tracks, 500);
        library.start().get(5L, TimeUnit.SECONDS);
        FakeAudio audio = new FakeAudio();
        MutableClock clock = new MutableClock(0L);
        MusicSystemManager manager = new MusicSystemManager(
                null, clock, new Random(SEED), library, audio, new NoGeneration());

        TrackRequest request = new TrackRequest(
                new com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint(
                        "overworld",
                        "minecraft:plains",
                        Set.of("minecraft:is_overworld"),
                        false,
                        "day",
                        "clear",
                        "exploring",
                        false,
                        false,
                        null),
                TrackLengthBucket.MEDIUM,
                com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority.AMBIENT,
                false);
        assertTrue(library.select(request).isEmpty());

        int writesBeforeTick = library.indexWriteCount();
        String diskThreadBeforeTick = library.lastDiskIoThread();
        String caller = Thread.currentThread().getName();

        manager.onTick(plains());
        clock.advance(12_000L);
        manager.onTick(plains());
        manager.awaitLibraryDiskWork();

        assertEquals(writesBeforeTick, library.indexWriteCount());
        assertEquals(diskThreadBeforeTick, library.lastDiskIoThread());
        assertFalse(caller.equals(library.lastDiskIoThread()));
        assertTrue(library.scannersRunning());
        assertTrue(audio.plays.isEmpty());
        library.close();
    }

    @RepeatedTest(20)
    @DisplayName("Session end persists the library once off the caller thread and later ticks do not save again")
    void sessionEndPersistsLibraryOnceOffCallerThread() throws Exception {
        Path tracks = Files.createTempDirectory("aimbient-session-library");
        LocalTrackLibrary library = new LocalTrackLibrary(tracks, 500);
        library.start().get(5L, TimeUnit.SECONDS);
        FakeAudio audio = new FakeAudio();
        MusicSystemManager manager = new MusicSystemManager(
                null, new MutableClock(0L), new Random(SEED), library, audio, new NoGeneration());
        String caller = Thread.currentThread().getName();
        int writesBeforeEnd = library.indexWriteCount();

        manager.onClientSessionEnded();
        assertFalse(caller.equals(library.lastDiskIoThread()));
        manager.awaitLibraryDiskWork();

        assertEquals(writesBeforeEnd + 1, library.indexWriteCount());
        assertEquals("aimbient-library-session", library.lastDiskIoThread());
        assertFalse(caller.equals(library.lastDiskIoThread()));
        assertFalse(library.scannersRunning());
        assertFalse(library.isClosed());
        assertTrue(audio.stopReasons.contains(FadeReason.SESSION_END));

        manager.onClientSessionEnded();
        manager.awaitLibraryDiskWork();
        assertEquals(writesBeforeEnd + 1, library.indexWriteCount());
        assertFalse(library.scannersRunning());

        manager.onTick(plains());
        manager.awaitLibraryDiskWork();
        assertTrue(library.scannersRunning());
        library.close();
    }

    @Test
    @DisplayName("Shutdown closes playback and stops library scanners")
    void shutdownClosesPlaybackAndLibrary() throws Exception {
        Path tracks = Files.createTempDirectory("aimbient-shutdown-library");
        LocalTrackLibrary library = new LocalTrackLibrary(tracks, 500);
        library.start().get(5L, TimeUnit.SECONDS);
        FakeAudio audio = new FakeAudio();
        MusicSystemManager manager = new MusicSystemManager(
                null, new MutableClock(0L), new Random(SEED), library, audio, new NoGeneration());

        manager.shutdown();

        assertTrue(manager.isShutdown());
        assertTrue(audio.closed);
        assertTrue(library.isClosed());
        assertFalse(library.scannersRunning());
    }

    @Test
    @DisplayName("YAML library.max_cache_mb reaches the production LocalTrackLibrary")
    void yamlMaxCacheMbReachesLibrary() throws Exception {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Library.MAX_CACHE_MB)).thenReturn(123);
        Path tracks = Files.createTempDirectory("aimbient-cache-library");

        LocalTrackLibrary library = MusicSystemManager.startProductionLibrary(config, tracks);
        try {
            library.start().get(5L, TimeUnit.SECONDS);
            assertEquals(123, library.maxCacheMb());
        } finally {
            library.close();
        }
    }

    private static WiringHarness playingAmbient() {
        WiringHarness harness = new WiringHarness(SEED, new NoGeneration());
        harness.observe(plains());
        harness.hold(plains(), 12_000L);
        if (harness.manager.getDirector().waitingForEntryDelay()) {
            harness.hold(plains(), harness.manager.getDirector().entryDelayDurationMillis());
        }
        assertEquals(MusicDirectorState.PLAYING, harness.manager.getDirector().state());
        return harness;
    }

    private static ContextSnapshot plains() {
        return snapshot(false, -1L, 0, Double.POSITIVE_INFINITY);
    }

    private static ContextSnapshot combatSnapshot(long now) {
        return snapshot(false, now, 3, 8.0);
    }

    private static ContextSnapshot snapshot(
            boolean paused, long lastDamageTaken, int hostileCount, double nearestHostile) {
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
                20.0f,
                lastDamageTaken,
                -1L,
                hostileCount,
                nearestHostile,
                false,
                false,
                List.of(),
                true,
                paused,
                "SURFACE",
                "",
                0.8f,
                "",
                false,
                false,
                false,
                0,
                hostileCount);
    }

    private static final class WiringHarness {
        final MutableClock clock = new MutableClock(0L);
        final FakeLibrary library = new FakeLibrary();
        final FakeAudio audio = new FakeAudio();
        final MusicSystemManager manager;

        WiringHarness(long seed, NoGeneration generation) {
            this.manager = new MusicSystemManager(
                    null, clock, new Random(seed), library, audio, generation);
        }

        void observe(ContextSnapshot snapshot) {
            manager.onTick(snapshot);
        }

        void hold(ContextSnapshot snapshot, long durationMillis) {
            long remaining = durationMillis;
            while (remaining > 0L) {
                long step = Math.min(1_000L, remaining);
                clock.advance(step);
                observe(snapshot);
                remaining -= step;
            }
        }
    }

    private static final class MutableClock extends Clock {
        private long millis;

        MutableClock(long startMillis) {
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

    private static final class FakeLibrary implements TrackLibraryPort {
        private int nextId = 1;

        @Override
        public Optional<LibraryTrack> select(TrackRequest request) {
            TrackLengthBucket bucket = request.lengthBucket();
            long duration = switch (bucket) {
                case SHORT -> 52_000L;
                case MEDIUM -> 105_000L;
                case LONG -> 165_000L;
                case EXTENDED -> 270_000L;
            };
            String id = "track-" + nextId++;
            return Optional.of(new LibraryTrack(
                    id, Path.of("fake", id + ".ogg"), duration, bucket, null, false, true));
        }

        @Override
        public void recordPlayed(String trackId) {
            // Test fake records nothing beyond selection.
        }

        @Override
        public void markUnplayable(String trackId) {
            // Test fake keeps every track playable.
        }
    }

    private static final class FakeAudio implements AudioPlaybackPort, AutoCloseable {
        final List<PlayCall> plays = new ArrayList<>();
        final List<FadeReason> stopReasons = new ArrayList<>();
        PlaybackListener listener;
        String currentTrackId = null;
        boolean closed;

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            plays.add(new PlayCall(track, options));
            currentTrackId = track.id();
            if (listener != null) {
                listener.onPlaybackStarted(track.id());
            }
        }

        @Override
        public void setLooping(boolean loop) {
            // Recorded through play options.
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            currentTrackId = null;
        }

        @Override
        public void setPaused(boolean paused) {
            // Pause is observed by the director.
        }

        @Override
        public void setDucked(boolean ducked) {
            // Ducking is observed by the director.
        }

        @Override
        public void stopAll(FadeReason reason) {
            stopReasons.add(reason);
            currentTrackId = null;
        }

        @Override
        public PlaybackSnapshot snapshot() {
            return new PlaybackSnapshot(currentTrackId != null, false, currentTrackId, 0L);
        }

        @Override
        public void setListener(PlaybackListener listener) {
            this.listener = listener;
        }

        PlaybackOptions lastOptions() {
            return plays.get(plays.size() - 1).options;
        }

        @Override
        public void close() {
            closed = true;
        }

        record PlayCall(LibraryTrack track, PlaybackOptions options) {
        }
    }
}
