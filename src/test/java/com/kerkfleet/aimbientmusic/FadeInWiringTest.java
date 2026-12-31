package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.DirectorSettings;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirector;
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
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Fade-in wiring through director settings. Fake clock and fixed seed.
 */
class FadeInWiringTest {

    private static final long SEED = 17L;

    @TempDir
    Path tempDir;

    private YamlConfigurationManager configManager;

    @AfterEach
    void tearDown() {
        if (configManager != null) {
            configManager.shutdown();
        }
    }

    @Test
    @DisplayName("fade_in_duration 4.0 gives ambient START a 4000 ms fade")
    void fourSecondsGivesAmbientStart4000Ms() throws IOException {
        DirectorSettings settings = settingsFor("fade_in_duration: 4.0\n      fade_in_migrated: true");
        assertEquals(4_000L, settings.fadeInMillis());
        Playback played = playAmbient(settings);
        assertEquals(TransitionMode.START, played.options.transition());
        assertEquals(4_000L, played.options.fadeInMillis());
        assertTrue(played.delayMillis >= 0L && played.delayMillis <= 2_000L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "0", "99"})
    @DisplayName("Out-of-range fade-in values clamp ambient START to 500 or 15000 ms")
    void clampsApplyToAmbientStart(String yamlValue) throws IOException {
        DirectorSettings settings = settingsFor(
                "fade_in_duration: " + yamlValue + "\n      fade_in_migrated: true");
        Playback played = playAmbient(settings);
        long expected = "99".equals(yamlValue) ? 15_000L : 500L;
        assertEquals(expected, played.options.fadeInMillis());
    }

    @ParameterizedTest
    @ValueSource(strings = {"auto", "NaN", "nope"})
    @DisplayName("auto, NaN, and invalid text keep the random 2000-6000 ms ambient fade")
    void autoAndInvalidKeepRandomAmbientFade(String yamlValue) throws IOException {
        DirectorSettings settings = settingsFor(
                "fade_in_duration: " + yamlValue + "\n      fade_in_migrated: true");
        assertTrue(settings.fadeInAuto());
        Playback played = playAmbient(settings);
        assertTrue(played.options.fadeInMillis() >= 2_000L && played.options.fadeInMillis() <= 6_000L);
    }

    @Test
    @DisplayName("Missing fade-in keeps the random 2000-6000 ms ambient fade")
    void missingKeepsRandomAmbientFade() throws IOException {
        DirectorSettings settings = settingsFor("fade_in_migrated: true");
        Playback played = playAmbient(settings);
        assertTrue(played.options.fadeInMillis() >= 2_000L && played.options.fadeInMillis() <= 6_000L);
    }

    @ParameterizedTest
    @ValueSource(longs = {500L, 4_000L, 15_000L})
    @DisplayName("Hard starts and combat crossfades keep previous timings at every fade-in")
    void hardStartsAndCrossfadesKeepPreviousTimings(long fadeInMillis) {
        DirectorSettings settings = DirectorSettings.defaults().withFadeInMillis(fadeInMillis);

        Harness combat = new Harness(SEED, settings);
        combat.library.matchAvailable = false;
        combat.finishWarmupWithoutAmbient();
        combat.library.matchAvailable = true;
        combat.observe(combatSnapshot(combat.clock.millis()));
        PlaybackOptions combatStart = combat.audio.lastOptions();
        assertEquals(TransitionMode.START, combatStart.transition());
        assertTrue(combatStart.fadeInMillis() >= 500L && combatStart.fadeInMillis() <= 1_000L);

        Harness playing = new Harness(SEED, settings.withMusicFrequency(
                com.kerkfleet.aimbientmusic.domain.models.MusicFrequency.CONTINUOUS));
        playing.finishWarmup();
        playing.completeEntryDelay();
        playing.observe(combatSnapshot(playing.clock.millis()));
        PlaybackOptions crossfade = playing.audio.lastOptions();
        assertEquals(TransitionMode.CROSSFADE, crossfade.transition());
        assertTrue(crossfade.fadeInMillis() >= 1_500L && crossfade.fadeInMillis() <= 2_000L);

        Harness boss = new Harness(SEED, settings);
        boss.library.matchAvailable = false;
        boss.finishWarmupWithoutAmbient();
        boss.library.matchAvailable = true;
        ContextSnapshot bossSnap = bossSnapshot();
        boss.observe(bossSnap);
        boss.hold(bossSnap, 5_000L);
        PlaybackOptions bossStart = boss.audio.lastOptions();
        assertTrue(bossStart.fadeInMillis() >= 500L && bossStart.fadeInMillis() <= 1_000L);
    }

    private DirectorSettings settingsFor(String playbackBody) throws IOException {
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        Path configFile = tempDir.resolve("aimbient-music.yml");
        copyBundledDefaults(defaultsFile);
        Files.writeString(configFile, """
                music_system:
                  audio:
                    playback:
                      %s
                """.formatted(playbackBody));
        if (configManager != null) {
            configManager.shutdown();
        }
        configManager = new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
        return MusicSystemManager.directorSettings(configManager);
    }

    private Playback playAmbient(DirectorSettings settings) {
        Harness harness = new Harness(SEED, settings);
        harness.finishWarmup();
        long delay = harness.director.entryDelayDurationMillis();
        harness.completeEntryDelay();
        return new Playback(harness.audio.lastOptions(), delay);
    }

    private static ContextSnapshot combatSnapshot(long now) {
        return snapshot(false, true, now);
    }

    private static ContextSnapshot bossSnapshot() {
        return snapshot(true, false, -1L);
    }

    private static ContextSnapshot snapshot(boolean boss, boolean combat, long lastDamage) {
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
                lastDamage,
                combat ? lastDamage : -1L,
                combat ? 1 : 0,
                combat ? 8.0d : Double.POSITIVE_INFINITY,
                boss,
                false,
                List.of(),
                true,
                false,
                "SURFACE",
                "",
                0.0f,
                "",
                false,
                false,
                false,
                0,
                combat ? 1 : 0);
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = FadeInWiringTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }

    private record Playback(PlaybackOptions options, long delayMillis) {
    }

    private static final class Harness {
        final MutableClock clock = new MutableClock(0L);
        final FakeLibrary library = new FakeLibrary();
        final FakeAudio audio = new FakeAudio();
        final MusicDirector director;
        ContextSnapshot current = plains();

        Harness(long seed, DirectorSettings settings) {
            this.director = new MusicDirector(
                    clock, new Random(seed), library, audio, new NoGeneration(), settings);
        }

        void observe(ContextSnapshot snapshot) {
            current = snapshot;
            director.onTick(snapshot);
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

        void finishWarmup() {
            observe(plains());
            hold(plains(), 12_000L);
        }

        void finishWarmupWithoutAmbient() {
            finishWarmup();
        }

        void completeEntryDelay() {
            if (director.waitingForEntryDelay()) {
                hold(current, director.entryDelayDurationMillis());
            }
        }
    }

    private static ContextSnapshot plains() {
        return snapshot(false, false, -1L);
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
        boolean matchAvailable = true;

        @Override
        public Optional<LibraryTrack> select(TrackRequest request) {
            if (!matchAvailable) {
                return Optional.empty();
            }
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
            // Looping is unused in these fade-in checks.
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            currentTrackId = null;
        }

        @Override
        public void setPaused(boolean paused) {
            // Pause is unused in these fade-in checks.
        }

        @Override
        public void setDucked(boolean ducked) {
            // Ducking is unused in these fade-in checks.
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
