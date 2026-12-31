package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.input.FlagSkipHotkey;
import com.kerkfleet.aimbientmusic.client.input.ToggleHotkey;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.FlaggedTrackIndex;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Fake-clock coverage for F7 Flag &amp; Skip: guards, toasts, persistence,
 * rapid presses, and the 2.0 s post-start window.
 */
class FlagSkipHotkeyTest {

    private static final long SEED = 3L;

    @TempDir
    Path tempDir;

    private YamlConfigurationManager configManager;
    private MusicSystemManager manager;

    @AfterEach
    void tearDown() {
        if (manager != null) {
            manager.shutdown();
        }
        if (configManager != null) {
            configManager.shutdown();
        }
    }

    @Test
    @DisplayName("Flag records the playing track, fades 1.5 s, and keeps the audio file")
    void flagRecordsFadesAndKeepsFile() throws IOException {
        Harness harness = startPlaying();
        String playing = harness.audio.currentTrackId;
        Path audioFile = harness.library.fileOf(playing);
        assertTrue(Files.isRegularFile(audioFile));

        assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        assertEquals(List.of(FlagSkipHotkey.TOAST_FLAGGED), harness.toasts);
        assertEquals(1_500L, harness.audio.fades.get(0).fadeMillis());
        assertEquals(FadeReason.SOFT_INTERRUPT, harness.audio.fades.get(0).reason());
        harness.manager.awaitFlagWrites();
        String saved = Files.readString(harness.flagFile);
        assertTrue(saved.contains("id: \"" + playing + "\""), saved);
        assertTrue(Files.isRegularFile(audioFile));
        assertTrue(harness.manager.flaggedTrackIndex().excludes(playing, ""));
    }

    @Test
    @DisplayName("Nothing playing, loading, cooldown, and toggled off write no flag")
    void nothingPlayingLoadingCooldownAndOffWriteNoFlag() throws IOException {
        Harness idle = startHarness(new FlagAwareLibrary(tempDir.resolve("idle")), new NoGeneration());
        assertFalse(FlagSkipHotkey.handle(true, true, false, idle.manager, idle.toasts::add));
        assertEquals(List.of(FlagSkipHotkey.TOAST_NOTHING), idle.toasts);
        idle.manager.awaitFlagWrites();
        assertFalse(Files.exists(idle.flagFile));
        idle.close();

        RecordingGeneration generation = new RecordingGeneration();
        generation.availability = GenerationAvailability.AVAILABLE;
        FlagAwareLibrary empty = new FlagAwareLibrary(tempDir.resolve("loading"));
        empty.matchAvailable = false;
        Harness loading = startHarness(empty, generation);
        loading.playUntilState(MusicDirectorState.LOADING_OR_GENERATING);
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, loading.manager.getDirector().state());
        loading.toasts.clear();
        assertFalse(FlagSkipHotkey.handle(true, true, false, loading.manager, loading.toasts::add));
        assertEquals(List.of(FlagSkipHotkey.TOAST_NOTHING), loading.toasts);
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, loading.manager.getDirector().state());
        loading.close();

        Harness cooldown = startPlaying();
        cooldown.audio.finishCurrent();
        cooldown.manager.onTick(plains());
        assertEquals(MusicDirectorState.COOLDOWN, cooldown.manager.getDirector().state());
        cooldown.toasts.clear();
        int fades = cooldown.audio.fades.size();
        assertFalse(FlagSkipHotkey.handle(true, true, false, cooldown.manager, cooldown.toasts::add));
        assertEquals(List.of(FlagSkipHotkey.TOAST_NOTHING), cooldown.toasts);
        assertEquals(fades, cooldown.audio.fades.size());
        cooldown.close();

        Harness off = startPlaying();
        ToggleHotkey.handle(true, true, false, off.manager, key -> {
        });
        off.toasts.clear();
        assertFalse(FlagSkipHotkey.handle(true, true, false, off.manager, off.toasts::add));
        assertEquals(List.of(FlagSkipHotkey.TOAST_NOTHING), off.toasts);
        off.manager.awaitFlagWrites();
        assertFalse(Files.exists(off.flagFile));
        off.close();
    }

    @Test
    @DisplayName("Screen, world, and hold guards match the toggle; lang lines are present")
    void screenWorldHoldGuardsAndLang() throws Exception {
        Harness harness = startPlaying();
        assertFalse(FlagSkipHotkey.handle(true, true, true, harness.manager, harness.toasts::add));
        assertTrue(harness.toasts.isEmpty());
        assertFalse(FlagSkipHotkey.handle(true, false, false, harness.manager, harness.toasts::add));
        assertFalse(FlagSkipHotkey.handle(false, true, false, harness.manager, harness.toasts::add));
        assertTrue(harness.manager.flaggedTrackIndex().isEmpty());

        String lang = Files.readString(Path.of("src/main/resources/assets/aimbientmusic/lang/en_us.json"));
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        assertTrue(lang.contains("\"aimbientmusic.toast.flagged\": \"Track flagged and skipped\""));
        assertTrue(lang.contains("\"aimbientmusic.toast.flagNothing\": \"No AImbient track is playing\""));
        assertTrue(lang.contains("\"aimbientmusic.toast.flagWait\": \"Wait for the next track to flag it\""));
        assertTrue(lang.contains("\"aimbientmusic.toast.allFlagged\": \"All matching tracks are flagged\""));
        assertTrue(events.contains("AimbientKeyMappings.FLAG_SKIP.consumeClick()"));
        assertTrue(events.contains("minecraft.screen != null"));
    }

    @Test
    @DisplayName("Crossfade flags the snapshot's current incoming track")
    void crossfadeFlagsIncomingSnapshotTrack() throws IOException {
        Harness harness = startPlaying();
        String outgoing = harness.audio.currentTrackId;
        String incoming = harness.library.otherId(outgoing);
        harness.audio.reportCrossfade(incoming);

        assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        harness.manager.awaitFlagWrites();
        assertTrue(harness.manager.flaggedTrackIndex().excludes(incoming, ""));
        assertFalse(harness.manager.flaggedTrackIndex().excludes(outgoing, ""));
    }

    @Test
    @DisplayName("Flagging the same track twice stores one entry")
    void doubleFlagStoresOneEntry() throws IOException {
        Harness harness = startPlaying();
        String playing = harness.audio.currentTrackId;
        assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        harness.manager.flaggedTracksStore().flag(playing, harness.library.sha256Of(playing).orElse(""));
        harness.manager.awaitFlagWrites();
        assertEquals(1, harness.manager.flaggedTrackIndex().snapshot().size());
        String saved = Files.readString(harness.flagFile);
        assertEquals(1, saved.split("id:").length - 1);
    }

    @Test
    @DisplayName("Flags persist across manager reload")
    void flagsPersistAcrossReload() throws IOException {
        Harness harness = startPlaying();
        String playing = harness.audio.currentTrackId;
        FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add);
        harness.manager.awaitFlagWrites();
        harness.manager.shutdown();
        harness.config.shutdown();

        YamlConfigurationManager reloaded = new YamlConfigurationManager(
                harness.configFile, harness.defaultsFile, mock(IMusicEventBus.class));
        MusicSystemManager restarted = new MusicSystemManager(
                reloaded,
                harness.clock,
                new Random(SEED),
                harness.library,
                new FakeAudio(),
                new NoGeneration(),
                tempDir);
        try {
            assertTrue(restarted.flaggedTrackIndex().excludes(playing, ""));
        } finally {
            restarted.shutdown();
            reloaded.shutdown();
        }
        this.manager = null;
        this.configManager = null;
    }

    @Test
    @DisplayName("Rapid-press guard at 0 ms and 1999 ms, then flag at 2000 ms")
    void rapidPressGuardThenFlagAtTwoSeconds() throws IOException {
        Harness harness = startPlaying();
        String first = harness.audio.currentTrackId;
        assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));

        harness.toasts.clear();
        assertFalse(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        assertEquals(List.of(FlagSkipHotkey.TOAST_WAIT), harness.toasts);

        harness.hold(1_500L);
        harness.completeEntryDelay();
        String second = harness.audio.currentTrackId;
        assertTrue(second != null && !second.equals(first), "next track should start after the fade");

        harness.toasts.clear();
        assertFalse(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        assertEquals(List.of(FlagSkipHotkey.TOAST_WAIT), harness.toasts);

        harness.hold(1_999L);
        harness.toasts.clear();
        assertFalse(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        assertEquals(List.of(FlagSkipHotkey.TOAST_WAIT), harness.toasts);
        assertFalse(harness.manager.flaggedTrackIndex().excludes(second, ""));

        harness.hold(1L);
        harness.toasts.clear();
        assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        assertEquals(List.of(FlagSkipHotkey.TOAST_FLAGGED), harness.toasts);
        assertTrue(harness.manager.flaggedTrackIndex().excludes(second, ""));
    }

    @Test
    @DisplayName("Ignored presses do not extend the 2.0 s window; hold flags only the first track")
    void ignoredPressDoesNotExtendWindowAndHoldFlagsOnce() throws IOException {
        Harness harness = startPlaying();
        String first = harness.audio.currentTrackId;
        assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        assertFalse(FlagSkipHotkey.handle(false, true, false, harness.manager, harness.toasts::add));
        harness.hold(1_500L);
        harness.completeEntryDelay();
        String second = harness.audio.currentTrackId;
        harness.hold(1_999L);
        harness.toasts.clear();
        assertFalse(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        harness.hold(1L);
        assertFalse(FlagSkipHotkey.handle(false, true, false, harness.manager, harness.toasts::add));
        harness.toasts.clear();
        assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        assertTrue(harness.manager.flaggedTrackIndex().excludes(first, ""));
        assertTrue(harness.manager.flaggedTrackIndex().excludes(second, ""));
        assertEquals(2, harness.manager.flaggedTrackIndex().snapshot().size());
    }

    @Test
    @DisplayName("Holding F7 across the guard window flags only the first track")
    void holdAcrossWindowFlagsOnlyFirstTrack() throws IOException {
        Harness harness = startPlaying();
        String first = harness.audio.currentTrackId;
        assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        for (int i = 0; i < 40; i++) {
            harness.clock.advance(100L);
            harness.manager.onTick(plains());
            assertFalse(FlagSkipHotkey.handle(false, true, false, harness.manager, harness.toasts::add));
        }
        assertEquals(1, harness.manager.flaggedTrackIndex().snapshot().size());
        assertTrue(harness.manager.flaggedTrackIndex().excludes(first, ""));
    }

    @Test
    @DisplayName("Guard beats nothing-playing after the skip fade starts")
    void guardBeatsNothingPlaying() throws IOException {
        Harness harness = startPlaying();
        FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add);
        harness.toasts.clear();
        assertFalse(harness.manager.getDirector().snapshotPlaying());
        assertFalse(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        assertEquals(List.of(FlagSkipHotkey.TOAST_WAIT), harness.toasts);
    }

    @Test
    @DisplayName("Malformed flagged-tracks.yml still skips, WARNs, and is not overwritten")
    void malformedFileStillSkipsWithoutOverwrite() throws IOException {
        Path flagFile = tempDir.resolve("aimbient-music").resolve("flagged-tracks.yml");
        Files.createDirectories(tempDir.resolve("aimbient-music"));
        Files.writeString(flagFile, "flagged: [unterminated");
        Harness harness = startPlaying();
        String playing = harness.audio.currentTrackId;
        assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        harness.manager.awaitFlagWrites();
        assertEquals("flagged: [unterminated", Files.readString(flagFile));
        assertTrue(harness.manager.flaggedTrackIndex().excludes(playing, ""));
        assertEquals(1_500L, harness.audio.fades.get(0).fadeMillis());
    }

    private Harness startPlaying() throws IOException {
        Harness harness = startHarness(new FlagAwareLibrary(tempDir.resolve("play-" + System.nanoTime())),
                new NoGeneration());
        harness.playUntilPlaying();
        return harness;
    }

    private Harness startHarness(FlagAwareLibrary library, GenerationPort generation) throws IOException {
        Harness harness = new Harness(tempDir, library, generation);
        this.configManager = harness.config;
        this.manager = harness.manager;
        return harness;
    }

    private static ContextSnapshot plains() {
        return new ContextSnapshot(
                "session-1",
                "overworld",
                "minecraft:plains",
                java.util.Set.of("minecraft:is_overworld"),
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

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = FlagSkipHotkeyTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private final class Harness {
        final Path configFile;
        final Path defaultsFile;
        final Path flagFile;
        final YamlConfigurationManager config;
        final MutableClock clock = new MutableClock(0L);
        final FakeAudio audio = new FakeAudio();
        final FlagAwareLibrary library;
        final MusicSystemManager manager;
        final List<String> toasts = new ArrayList<>();

        Harness(Path root, FlagAwareLibrary library, GenerationPort generation) throws IOException {
            String suffix = Long.toString(System.nanoTime());
            this.configFile = root.resolve("aimbient-music-" + suffix + ".yml");
            this.defaultsFile = root.resolve("music-config-defaults-" + suffix + ".yml");
            this.flagFile = root.resolve("aimbient-music").resolve("flagged-tracks.yml");
            this.library = library;
            copyBundledDefaults(defaultsFile);
            Files.writeString(configFile, """
                    music_system:
                      player_settings:
                        enabled: true
                        music_frequency: balanced
                        track_length: dynamic
                        generation_frequency: 100
                    """);
            this.config = new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
            this.manager = new MusicSystemManager(
                    config, clock, new Random(SEED), library, audio, generation, root);
        }

        void playUntilPlaying() {
            playUntilState(MusicDirectorState.PLAYING);
            completeEntryDelay();
        }

        void playUntilState(MusicDirectorState wanted) {
            ContextSnapshot snapshot = plains();
            manager.onTick(snapshot);
            for (int i = 0; i < 40 && manager.getDirector().state() != wanted; i++) {
                clock.advance(1_000L);
                manager.onTick(snapshot);
            }
        }

        void completeEntryDelay() {
            if (manager.getDirector().waitingForEntryDelay()) {
                hold(manager.getDirector().entryDelayDurationMillis());
            }
        }

        void hold(long durationMillis) {
            long remaining = durationMillis;
            while (remaining > 0L) {
                long step = Math.min(1_000L, remaining);
                clock.advance(step);
                manager.onTick(plains());
                remaining -= step;
            }
        }

        void close() {
            manager.shutdown();
            config.shutdown();
            if (FlagSkipHotkeyTest.this.manager == manager) {
                FlagSkipHotkeyTest.this.manager = null;
                FlagSkipHotkeyTest.this.configManager = null;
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

    private static final class FlagAwareLibrary implements TrackLibraryPort {
        private final Map<String, LibraryTrack> tracks = new LinkedHashMap<>();
        private FlaggedTrackIndex flags = new FlaggedTrackIndex();
        boolean matchAvailable = true;
        private boolean lastAllFlagged;

        FlagAwareLibrary(Path directory) throws IOException {
            Files.createDirectories(directory);
            add(directory, "track-a", "sha-a");
            add(directory, "track-b", "sha-b");
        }

        private void add(Path directory, String id, String sha) throws IOException {
            Path file = directory.resolve(id + ".ogg");
            Files.writeString(file, sha);
            tracks.put(id, new LibraryTrack(
                    id, file, 105_000L, TrackLengthBucket.MEDIUM, null, false, true));
        }

        Path fileOf(String id) {
            return tracks.get(id).file();
        }

        String otherId(String id) {
            return "track-a".equals(id) ? "track-b" : "track-a";
        }

        @Override
        public Optional<LibraryTrack> select(TrackRequest request) {
            lastAllFlagged = false;
            if (!matchAvailable) {
                return Optional.empty();
            }
            LibraryTrack open = null;
            boolean any = false;
            for (LibraryTrack track : tracks.values()) {
                any = true;
                if (!flags.excludes(track.id(), sha256Of(track.id()).orElse(""))) {
                    open = track;
                    break;
                }
            }
            if (open == null && any) {
                lastAllFlagged = true;
            }
            return Optional.ofNullable(open);
        }

        @Override
        public void recordPlayed(String trackId) {
            // Recency is unused in these flag checks.
        }

        @Override
        public void markUnplayable(String trackId) {
            tracks.remove(trackId);
        }

        @Override
        public void setFlaggedTracks(FlaggedTrackIndex index) {
            this.flags = index == null ? new FlaggedTrackIndex() : index;
        }

        @Override
        public Optional<String> sha256Of(String trackId) {
            if ("track-a".equals(trackId)) {
                return Optional.of("sha-a");
            }
            if ("track-b".equals(trackId)) {
                return Optional.of("sha-b");
            }
            return Optional.empty();
        }

        @Override
        public boolean lastSelectAllMatchingFlagged() {
            return lastAllFlagged;
        }
    }

    private static final class FakeAudio implements AudioPlaybackPort {
        PlaybackListener listener;
        String currentTrackId;
        String snapshotTrackId;
        final List<FadeCall> fades = new ArrayList<>();

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            currentTrackId = track.id();
            snapshotTrackId = track.id();
            if (listener != null) {
                listener.onPlaybackStarted(track.id());
            }
        }

        @Override
        public void setLooping(boolean loop) {
            // Looping is unused in these flag checks.
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            fades.add(new FadeCall(fadeMillis, reason));
            endCurrent(PlaybackEndReason.STOPPED);
        }

        @Override
        public void setPaused(boolean paused) {
            // Pause is unused in these flag checks.
        }

        @Override
        public void setDucked(boolean ducked) {
            // Duck is unused in these flag checks.
        }

        @Override
        public void stopAll(FadeReason reason) {
            endCurrent(PlaybackEndReason.STOPPED);
        }

        @Override
        public PlaybackSnapshot snapshot() {
            String id = snapshotTrackId != null ? snapshotTrackId : currentTrackId;
            return new PlaybackSnapshot(id != null, false, id, 0L, 0);
        }

        @Override
        public void setListener(PlaybackListener listener) {
            this.listener = listener;
        }

        void reportCrossfade(String incomingId) {
            snapshotTrackId = incomingId;
        }

        void finishCurrent() {
            endCurrent(PlaybackEndReason.FINISHED);
        }

        private void endCurrent(PlaybackEndReason reason) {
            if (currentTrackId == null) {
                snapshotTrackId = null;
                return;
            }
            String ended = currentTrackId;
            currentTrackId = null;
            snapshotTrackId = null;
            if (listener != null) {
                listener.onPlaybackEnded(ended, reason);
            }
        }

        record FadeCall(long fadeMillis, FadeReason reason) {
        }
    }

    private static final class RecordingGeneration implements GenerationPort {
        GenerationAvailability availability = GenerationAvailability.UNAVAILABLE;

        @Override
        public GenerationAvailability availability() {
            return availability;
        }

        @Override
        public void requestAsync(TrackRequest request, String requestId) {
            // Fake generation never spends credits.
        }

        @Override
        public void cancel(String requestId) {
            // Fake generation has nothing in flight.
        }
    }
}
