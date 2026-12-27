package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalInt;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.generation.GenerationBudgetGate;
import com.kerkfleet.aimbientmusic.generation.PlayableMatchSignal;

/**
 * Captures playback lifecycle log lines from the director.
 */
class PlaybackLifecycleLogTest {

    private static final long SEED = 21L;

    @Test
    @DisplayName("Saved ambient start logs track id, lane, and saved source")
    void savedAmbientStartLogsTrackLaneAndSource() {
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            DirectorHarness harness = playingAmbient();
            String trackId = harness.audio.currentTrackId;
            String captured = logs.joined();
            assertTrue(captured.contains("INFO:Playback start track=" + trackId
                    + " lane=AMBIENT source=saved"), captured);
        }
    }

    @Test
    @DisplayName("Ambient fade-out logs reason and duration, then a stop line")
    void ambientFadeAndStopLogReasonAndDuration() {
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            DirectorHarness harness = playingAmbient();
            String trackId = harness.audio.currentTrackId;
            harness.holdCurrent(MusicDirector.AMBIENT_MIN_PLAY_MILLIS);
            ContextSnapshot cave = Snapshots.builder()
                    .environment(ContextFingerprint.ENVIRONMENT_CAVE)
                    .build();
            harness.observe(cave);
            harness.hold(cave, ContextStabilizer.UNDERGROUND_DWELL_MILLIS);
            harness.observe(harness.current);

            String captured = logs.joined();
            assertTrue(captured.contains("INFO:Playback fade-out reason=ambient_shift duration_ms="
                    + DirectorSettings.DEFAULT_FADE_OUT_MILLIS), captured);
            assertEquals(1, count(logs, "Playback fade-out"), captured);
            assertTrue(captured.contains("INFO:Playback stop track=" + trackId), captured);
        }
    }

    @Test
    @DisplayName("Combat start crossfades and logs lane COMBAT")
    void combatStartLogsCrossfadeAndLane() {
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            DirectorHarness harness = playingAmbient();
            enterCombat(harness);
            harness.completeEntryDelay();
            String captured = logs.joined();
            assertTrue(captured.contains("INFO:Playback crossfade track="), captured);
            assertEquals(1, count(logs, "Playback crossfade"), captured);
            assertTrue(captured.contains("lane=COMBAT source=saved"), captured);
        }
    }

    @Test
    @DisplayName("Loop wrap and loop-cap rotation emit concise lines")
    void loopWrapAndRotationLog() {
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            DirectorHarness harness = combatHarness();
            enterCombat(harness);
            harness.completeEntryDelay();
            String trackId = harness.audio.currentTrackId;

            holdCombat(harness, FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "clock").durationMillis());
            harness.audio.wrapOnce();
            holdCombat(harness, 1_000L);
            holdCombat(harness, FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "clock").durationMillis());
            harness.audio.wrapOnce();
            holdCombat(harness, 1_000L);
            harness.audio.finishCurrent();
            holdCombat(harness, 1_000L);

            String captured = logs.joined();
            assertTrue(captured.contains("INFO:Playback loop wrap track=" + trackId + " completed=1"),
                    captured);
            assertTrue(captured.contains("INFO:Playback loop wrap track=" + trackId + " completed=2"),
                    captured);
            assertEquals(2, count(logs, "Playback loop wrap"), captured);
            assertTrue(captured.contains("INFO:Playback loop 3 track=" + trackId + " loop_length_ms="),
                    captured);
            assertTrue(captured.contains("fade_out_ms=" + DirectorSettings.DEFAULT_FADE_OUT_MILLIS),
                    captured);
            assertEquals(1, count(logs, "Playback loop 3"), captured);
            assertTrue(captured.contains("INFO:Playback loop-cap rotation lane=COMBAT"), captured);
            assertTrue(captured.contains("INFO:Combat cooldown kind=loop_rotation"), captured);
            assertTrue(captured.contains("INFO:Playback fade-out reason=loop_rotation duration_ms="
                    + DirectorSettings.DEFAULT_FADE_OUT_MILLIS), captured);
        }
    }

    @Test
    @DisplayName("Combat end logs re-entry cooldown activation")
    void combatEndLogsReentryCooldown() {
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            DirectorHarness harness = combatHarness();
            enterCombat(harness);
            harness.completeEntryDelay();
            holdCombat(harness, DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS);
            harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
            if (harness.director.state() == MusicDirectorState.PLAYING) {
                harness.hold(Snapshots.plains(), DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS);
            }

            String captured = logs.joined();
            assertTrue(captured.contains("INFO:Playback fade-out reason=combat_end duration_ms="
                    + DirectorSettings.DEFAULT_FADE_OUT_MILLIS), captured);
            assertTrue(captured.contains("INFO:Combat cooldown kind=reentry duration_ms="
                    + DirectorSettings.DEFAULT_COMBAT_REENTRY_COOLDOWN_MILLIS), captured);
        }
    }

    @Test
    @DisplayName("Marathon breather logs cooldown activation")
    void marathonBreatherLogsCooldown() {
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            DirectorHarness harness = combatHarness();
            enterCombat(harness);
            harness.completeEntryDelay();
            holdCombat(harness, DirectorSettings.DEFAULT_COMBAT_MARATHON_MILLIS);
            harness.audio.finishCurrent();
            holdCombat(harness, 1_000L);

            String captured = logs.joined();
            assertTrue(captured.contains("INFO:Combat cooldown kind=marathon_breather duration_ms="
                    + DirectorSettings.DEFAULT_COMBAT_MARATHON_BREATHER_MILLIS), captured);
            assertTrue(captured.contains("INFO:Playback fade-out reason=marathon_breather"), captured);
        }
    }

    @Test
    @DisplayName("Generation wait and timeout fallback emit concise lines")
    void generationWaitAndTimeoutFallbackLog() {
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            WaitHarness harness = WaitHarness.playing();
            harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
            harness.finishWarmupWithMatch();
            assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
            assertTrue(logs.joined().contains(
                    "INFO:Generation wait lane=AMBIENT timeout_ms="
                            + MusicDirector.AMBIENT_BOSS_GENERATION_WAIT_MILLIS),
                    logs.joined());

            harness.hold(MusicDirector.AMBIENT_BOSS_GENERATION_WAIT_MILLIS);
            harness.completeEntryDelay();
            String captured = logs.joined();
            assertTrue(captured.contains("INFO:Generation wait timeout fallback track=saved-ambient"),
                    captured);
            assertTrue(captured.contains(
                    "INFO:Playback start track=saved-ambient lane=AMBIENT source=saved"), captured);
            assertEquals("saved-ambient", harness.audio.currentTrackId);
        }
    }

    @Test
    @DisplayName("Fresh generated track start logs source=generated")
    void generatedTrackStartLogsGeneratedSource() {
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            WaitHarness harness = WaitHarness.playing();
            harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
            harness.finishWarmupWithMatch();
            harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-ambient"));
            harness.finishAndSave();
            harness.observe();
            harness.completeEntryDelay();

            String captured = logs.joined();
            assertTrue(captured.contains(
                    "INFO:Playback start track=fresh-ambient lane=AMBIENT source=generated"), captured);
            assertFalse(captured.contains("timeout fallback"), captured);
        }
    }

    private static long count(LogCapture logs, String needle) {
        return logs.messages().stream().filter(line -> line.contains(needle)).count();
    }

    private static DirectorHarness playingAmbient() {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults()
                        .withMusicFrequency(MusicFrequency.CONTINUOUS)
                        .withGenerationFrequency(0));
        harness.library.matchAvailable = true;
        harness.library.pinTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "ambient-log"));
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }

    private static DirectorHarness combatHarness() {
        DirectorHarness harness = new DirectorHarness(
                SEED + 1,
                DirectorSettings.defaults().withGenerationFrequency(0));
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        harness.library.pinTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "combat-log"));
        return harness;
    }

    private static void enterCombat(DirectorHarness harness) {
        harness.observe(combatSnapshot(harness));
    }

    private static void holdCombat(DirectorHarness harness, long durationMillis) {
        harness.hold(combatSnapshot(harness), durationMillis);
    }

    private static ContextSnapshot combatSnapshot(DirectorHarness harness) {
        return Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build();
    }

    private static final class WaitHarness {
        final MutableClock clock = new MutableClock(0L);
        final FakeTrackLibrary library = new FakeTrackLibrary();
        final FakeAudioPlayback audio = new FakeAudioPlayback();
        final RecordingGeneration inner = new RecordingGeneration();
        final LastMatch match = new LastMatch();
        final GenerationBudgetGate gate;
        final MusicDirector director;
        ContextSnapshot current = Snapshots.plains();

        private WaitHarness() {
            library.matchAvailable = true;
            inner.availability = GenerationAvailability.AVAILABLE;
            match.playable = true;
            gate = new GenerationBudgetGate(inner, SeededRandom.of(26L), () -> 100, match);
            director = new MusicDirector(
                    clock,
                    SeededRandom.of(SEED + 2),
                    library,
                    audio,
                    gate,
                    DirectorSettings.defaults()
                            .withMusicFrequency(MusicFrequency.CONTINUOUS)
                            .withGenerationFrequency(100));
        }

        static WaitHarness playing() {
            return new WaitHarness();
        }

        void finishWarmupWithMatch() {
            library.matchAvailable = true;
            match.playable = true;
            observe();
            hold(DirectorSettings.DEFAULT_WARMUP_MILLIS);
        }

        void observe() {
            match.playable = library.matchAvailable;
            director.onTick(current);
            if (!audio.plays.isEmpty()) {
                gate.noteTrackStarted();
            }
        }

        void hold(long durationMillis) {
            long remaining = durationMillis;
            while (remaining > 0L) {
                long step = Math.min(1_000L, remaining);
                clock.advance(step);
                observe();
                remaining -= step;
            }
        }

        void completeEntryDelay() {
            if (director.waitingForEntryDelay()) {
                hold(director.entryDelayDurationMillis());
            }
        }

        void finishAndSave() {
            library.matchAvailable = true;
            match.playable = true;
            gate.complete(inner.lastRequestId);
        }
    }

    private static final class LastMatch implements PlayableMatchSignal {
        boolean playable;

        @Override
        public boolean lastSelectHadPlayableMatch() {
            return playable;
        }

        @Override
        public OptionalInt lastSelectionRung() {
            return playable ? OptionalInt.of(1) : OptionalInt.empty();
        }
    }

    private static final class RecordingGeneration implements GenerationPort {
        GenerationAvailability availability = GenerationAvailability.UNAVAILABLE;
        String lastRequestId;

        @Override
        public GenerationAvailability availability() {
            return availability;
        }

        @Override
        public void requestAsync(TrackRequest request, String requestId) {
            lastRequestId = requestId;
        }

        @Override
        public void cancel(String requestId) {
            lastRequestId = null;
        }
    }
}
