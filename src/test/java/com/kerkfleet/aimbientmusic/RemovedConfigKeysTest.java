package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.audio.VanillaMusicSuppressionPolicy;
import com.kerkfleet.aimbientmusic.client.gui.StatusSnapshot;
import com.kerkfleet.aimbientmusic.client.input.ToggleHotkey;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationSource;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.library.SyntheticWav;

/**
 * Removed config keys load, drop on save, and do not change playback or status.
 */
class RemovedConfigKeysTest {

    private static final List<String> REMOVED = List.of(
            "temperature_threshold",
            "enable_temperature_fallback",
            "nether_category_override",
            "end_category_override",
            "log_categorization_decisions",
            "disable_vanilla_music");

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
    @DisplayName("Bundled defaults and a fresh install omit the six removed keys")
    void freshInstallOmitsRemovedKeys() throws IOException {
        String bundled = bundledDefaults();
        for (String key : REMOVED) {
            assertFalse(bundled.contains(key), key);
        }
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        Path configFile = tempDir.resolve("aimbient-music.yml");
        Files.writeString(defaultsFile, bundled);
        new YamlConfigurationSource(configFile, defaultsFile);
        String written = Files.readString(configFile);
        for (String key : REMOVED) {
            assertFalse(written.contains(key), written);
        }
    }

    @Test
    @DisplayName("An old file with removed keys loads, keeps other values, and drops them on save")
    void oldFileLoadsAndDropsRemovedKeysOnSave() throws IOException {
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        Path configFile = tempDir.resolve("old.yml");
        copyBundledDefaults(defaultsFile);
        Files.writeString(configFile, oldFile(true));
        configManager = new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
        assertEquals("sparse", configManager.getConfig(MusicConfigDefaults.Player.MUSIC_FREQUENCY));
        assertEquals(0.25d, configManager.getConfig(MusicConfigDefaults.Audio.VOLUME_MASTER));
        configManager.getSource().save();
        String saved = Files.readString(configFile);
        for (String key : REMOVED) {
            assertFalse(saved.contains(key), saved);
        }
        assertTrue(saved.contains("music_frequency: sparse"), saved);
        assertTrue(saved.contains("master: 0.25"), saved);
    }

    @Test
    @DisplayName("Playback and vanilla suppression match for old disable_vanilla_music true or false")
    void playbackIgnoresOldDisableVanillaFlag() throws IOException {
        PlaybackSample enabled = playOldFile(true, 21L);
        PlaybackSample disabled = playOldFile(false, 21L);
        assertEquals(enabled.trackId, disabled.trackId);
        assertEquals(enabled.fadeInMillis, disabled.fadeInMillis);
        assertEquals(enabled.transition, disabled.transition);
        assertTrue(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:music.game", "MUSIC", true));
        assertTrue(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:music.game", "MUSIC", true));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:music.game", "MUSIC", false));
    }

    @Test
    @DisplayName("Status vanilla line matches ownership after the toggle hotkey")
    void statusLineMatchesOwnershipAfterToggle() throws IOException {
        Path defaultsFile = tempDir.resolve("toggle-defaults.yml");
        Path configFile = tempDir.resolve("toggle.yml");
        copyBundledDefaults(defaultsFile);
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    enabled: true
                """);
        configManager = new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
        MutableClock clock = new MutableClock(0L);
        FakeAudio audio = new FakeAudio();
        manager = new MusicSystemManager(
                configManager, clock, new Random(3L), new FakeLibrary(), audio, new NoGeneration());
        playUntilPlaying(clock);
        ClientMusicShell shell = new ClientMusicShell(modId -> false, new YieldPreference());
        shell.acceptClientTick(true, true, 20L, true, true, () -> {
        }, () -> {
        });
        IConfigurationManager statusConfig = mock(IConfigurationManager.class);
        when(statusConfig.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(false);

        StatusSnapshot owning = StatusSnapshot.read(
                statusConfig, true, false, false, "Mode: Hosted (Creator-Funded Catalog)", shell.ownsMusic());
        assertTrue(shell.ownsMusic());
        assertTrue(owning.messageKeys().contains("aimbientmusic.status.vanillaDisabled"));

        assertTrue(ToggleHotkey.handle(true, true, false, manager, key -> {
        }));
        shell.releasePlayerDisabled();
        shell.acceptClientTick(true, true, 21L, true, manager.playerEnabled(), () -> {
        }, () -> {
        });
        StatusSnapshot released = StatusSnapshot.read(
                statusConfig, true, false, false, "Mode: Hosted (Creator-Funded Catalog)", shell.ownsMusic());
        assertFalse(shell.ownsMusic());
        assertTrue(released.messageKeys().contains("aimbientmusic.status.vanillaKept"));

        assertTrue(ToggleHotkey.handle(true, true, false, manager, key -> {
        }));
        shell.acceptClientTick(true, true, 40L, true, manager.playerEnabled(), () -> {
        }, () -> {
        });
        StatusSnapshot restored = StatusSnapshot.read(
                statusConfig, true, false, false, "Mode: Hosted (Creator-Funded Catalog)", shell.ownsMusic());
        assertTrue(shell.ownsMusic());
        assertTrue(restored.messageKeys().contains("aimbientmusic.status.vanillaDisabled"));
    }

    private PlaybackSample playOldFile(boolean disableVanilla, long seed) throws IOException {
        Path defaultsFile = tempDir.resolve("play-" + disableVanilla + "-defaults.yml");
        Path configFile = tempDir.resolve("play-" + disableVanilla + ".yml");
        Path tracks = tempDir.resolve("play-" + disableVanilla).resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticWav.write(tracks.resolve("fixture.wav"), 105_000L);
        copyBundledDefaults(defaultsFile);
        Files.writeString(configFile, oldFile(disableVanilla));
        YamlConfigurationManager config = new YamlConfigurationManager(
                configFile, defaultsFile, mock(IMusicEventBus.class));
        MutableClock clock = new MutableClock(0L);
        FakeAudio audio = new FakeAudio();
        MusicSystemManager playing = new MusicSystemManager(
                config, clock, new Random(seed), new FakeLibrary(), audio, new NoGeneration());
        try {
            ContextSnapshot snapshot = plains();
            playing.onTick(snapshot);
            for (int i = 0; i < 30 && playing.getDirector().state() != MusicDirectorState.PLAYING; i++) {
                clock.advance(1_000L);
                playing.onTick(snapshot);
            }
            if (playing.getDirector().waitingForEntryDelay()) {
                clock.advance(playing.getDirector().entryDelayDurationMillis());
                playing.onTick(snapshot);
            }
            assertEquals(MusicDirectorState.PLAYING, playing.getDirector().state());
            PlaybackOptions options = audio.lastOptions();
            return new PlaybackSample(audio.currentTrackId, options.fadeInMillis(), options.transition().name());
        } finally {
            playing.shutdown();
            config.shutdown();
        }
    }

    private void playUntilPlaying(MutableClock clock) {
        MusicSystemManager playing = Objects.requireNonNull(manager, "manager");
        ContextSnapshot snapshot = plains();
        playing.onTick(snapshot);
        for (int i = 0; i < 30 && playing.getDirector().state() != MusicDirectorState.PLAYING; i++) {
            clock.advance(1_000L);
            playing.onTick(snapshot);
        }
        if (playing.getDirector().waitingForEntryDelay()) {
            clock.advance(playing.getDirector().entryDelayDurationMillis());
            playing.onTick(snapshot);
        }
    }

    private static String oldFile(boolean disableVanilla) {
        return """
                music_system:
                  player_settings:
                    music_frequency: sparse
                  audio:
                    volume:
                      master: 0.25
                    playback:
                      disable_vanilla_music: %s
                      fade_in_duration: 2.0
                  algorithm:
                    biome_categorization:
                      temperature_threshold: 0.3
                      enable_temperature_fallback: true
                      nether_category_override: nether
                      end_category_override: end
                      log_categorization_decisions: false
                """.formatted(disableVanilla);
    }

    private static ContextSnapshot plains() {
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

    private static String bundledDefaults() throws IOException {
        try (InputStream input = RemovedConfigKeysTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        Files.writeString(destination, bundledDefaults());
    }

    private record PlaybackSample(String trackId, long fadeInMillis, String transition) {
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
        @Override
        public Optional<LibraryTrack> select(TrackRequest request) {
            TrackLengthBucket bucket = request.lengthBucket();
            return Optional.of(new LibraryTrack(
                    "track-1", Path.of("fake", "track-1.ogg"), 105_000L, bucket, null, false, true));
        }

        @Override
        public void recordPlayed(String trackId) {
            // Fake library keeps every track playable.
        }

        @Override
        public void markUnplayable(String trackId) {
            // Fake library keeps every track playable.
        }
    }

    private static final class FakeAudio implements AudioPlaybackPort {
        final List<PlaybackOptions> plays = new ArrayList<>();
        PlaybackListener listener;
        String currentTrackId;

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            plays.add(options);
            currentTrackId = track.id();
            if (listener != null) {
                listener.onPlaybackStarted(track.id());
            }
        }

        PlaybackOptions lastOptions() {
            return plays.get(plays.size() - 1);
        }

        @Override
        public void setLooping(boolean loop) {
            // Looping is unused in these checks.
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            currentTrackId = null;
        }

        @Override
        public void setPaused(boolean paused) {
            // Pause is unused in these checks.
        }

        @Override
        public void setDucked(boolean ducked) {
            // Ducking is unused in these checks.
        }

        @Override
        public void stopAll(FadeReason reason) {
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
    }
}
