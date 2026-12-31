package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.Yaml;

import com.kerkfleet.aimbientmusic.MusicSystemManager;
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
 * Every bundled default key is supported, and old plus new configs can play.
 */
class SupportedConfigKeysTest {

    private static final Set<String> SUPPORTED = Set.of(
            "music_system.player_settings.enabled",
            "music_system.player_settings.music_frequency",
            "music_system.player_settings.track_length",
            "music_system.player_settings.generation_frequency",
            "music_system.player_settings.combat_intensity",
            "music_system.audio.volume.master",
            "music_system.audio.playback.fade_in_duration",
            "music_system.audio.playback.fade_in_migrated",
            "music_system.audio.playback.fade_out_duration",
            "music_system.audio.playback.crossfade_curve",
            "music_system.audio.playback.duck_level",
            "music_system.audio.playback.duck_duration_ms",
            "music_system.debug.enable_logging",
            "music_system.algorithm.combat_detection.boss_proximity_radius_blocks",
            "music_system.algorithm.combat_detection.generation_wait_seconds",
            "music_system.algorithm.combat_detection.min_play_seconds",
            "music_system.algorithm.combat_detection.min_play_migrated",
            "music_system.algorithm.combat_detection.loop_cap",
            "music_system.algorithm.combat_detection.reentry_cooldown_seconds",
            "music_system.algorithm.combat_detection.marathon_seconds",
            "music_system.algorithm.combat_detection.marathon_breather_seconds",
            "music_system.algorithm.biome_categorization.forest_tags",
            "music_system.algorithm.biome_categorization.plains_tags",
            "music_system.algorithm.biome_categorization.mountain_tags",
            "music_system.algorithm.biome_categorization.desert_tags",
            "music_system.algorithm.biome_categorization.jungle_tags",
            "music_system.algorithm.biome_categorization.savanna_tags",
            "music_system.algorithm.biome_categorization.water_tags",
            "music_system.algorithm.biome_categorization.frozen_tags",
            "music_system.algorithm.biome_categorization.swamp_tags",
            "music_system.algorithm.biome_categorization.cave_tags",
            "connection.mode",
            "connection.server_url",
            "connection.free_pack_catalog_url",
            "connection.free_pack_download_consent",
            "connection.free_pack_cache_mb",
            "connection.free_pack_cache_limit_migrated",
            "connection.session_cache_mb",
            "connection.llm_base_url",
            "connection.llm_model",
            "connection.stability.model",
            "connection.stability.hourly_generation_cap",
            "library.max_cache_mb");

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
    @DisplayName("Every leaf key in bundled defaults is on the supported-keys list")
    void bundledDefaultLeavesMatchSupportedKeys() throws IOException {
        Set<String> leaves = leafKeys(bundledDefaults());
        assertEquals(SUPPORTED, leaves);
    }

    @Test
    @DisplayName("Bundled defaults and a pre-upgrade player config start playback")
    void defaultsAndPreUpgradeConfigStartPlayback() throws IOException {
        play("""
                music_system:
                  player_settings:
                    enabled: true
                """);
        play("""
                music_system:
                  audio:
                    playback:
                      fade_in_duration: 2.0
                      disable_vanilla_music: false
                  algorithm:
                    biome_categorization:
                      temperature_threshold: 0.3
                      enable_temperature_fallback: true
                      nether_category_override: nether
                      end_category_override: end
                      log_categorization_decisions: true
                      forest_tags:
                        - "minecraft:is_forest"
                        - "forge:is_forest"
                        - "forge:is_coniferous"
                        - "forge:is_birch"
                """);
    }

    private void play(String yaml) throws IOException {
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        Path configFile = tempDir.resolve("play.yml");
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticWav.write(tracks.resolve("fixture.wav"), 105_000L);
        copyBundledDefaults(defaultsFile);
        Files.writeString(configFile, yaml);
        if (manager != null) {
            manager.shutdown();
        }
        if (configManager != null) {
            configManager.shutdown();
        }
        configManager = new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
        MutableClock clock = new MutableClock(0L);
        FakeAudio audio = new FakeAudio();
        manager = new MusicSystemManager(
                configManager, clock, new Random(17L), new FakeLibrary(), audio, new NoGeneration());
        ContextSnapshot snapshot = plains();
        manager.onTick(snapshot);
        for (int i = 0; i < 30 && manager.getDirector().state() != MusicDirectorState.PLAYING; i++) {
            clock.advance(1_000L);
            manager.onTick(snapshot);
        }
        if (manager.getDirector().waitingForEntryDelay()) {
            clock.advance(manager.getDirector().entryDelayDurationMillis());
            manager.onTick(snapshot);
        }
        assertEquals(MusicDirectorState.PLAYING, manager.getDirector().state());
        assertFalse(audio.plays.isEmpty());
        assertTrue(audio.lastOptions().fadeInMillis() > 0L);
    }

    private static Set<String> leafKeys(String yaml) {
        Object loaded = new Yaml().load(yaml);
        Set<String> leaves = new LinkedHashSet<>();
        collectLeaves("", loaded, leaves);
        return leaves;
    }

    private static void collectLeaves(String prefix, Object node, Set<String> leaves) {
        if (node instanceof java.util.Map<?, ?> map) {
            for (java.util.Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                String path = prefix.isEmpty() ? key : prefix + "." + key;
                collectLeaves(path, entry.getValue(), leaves);
            }
            return;
        }
        leaves.add(prefix);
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
        try (InputStream input = SupportedConfigKeysTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        Files.writeString(destination, bundledDefaults());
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
