package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.generation.ByokHourlyGenerationCap;
import com.kerkfleet.aimbientmusic.generation.GenerationBudgetGate;
import com.kerkfleet.aimbientmusic.generation.PlayableMatchSignal;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;

/**
 * Single in-flight BYOK generation: the director must not cancel or re-fire at
 * 30 s while a request is still running.
 */
class MusicDirectorInFlightGenerationTest {

    private static final long SEED = 51L;
    private static final long GATE_SEED = 26L;
    private static final long POLL_TIMEOUT_MILLIS = 180_000L;

    @Test
    @DisplayName("Regression: director does not cancel an in-flight generation at 30 s")
    void doesNotCancelInFlightGenerationAtThirtySeconds() {
        Harness harness = Harness.loading();
        harness.startLoading();

        harness.hold(31_000L);

        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.inner.cancelled.isEmpty(), "in-flight generation must not be cancelled at 30 s");
        assertEquals(1, harness.inner.requests.size());
        assertTrue(harness.gate.inFlight());
    }

    @Test
    @DisplayName("Fake Stability call of 31-120 s is not cancelled and is saved once")
    void slowGenerationIsSavedOnceWithoutASecondRequest() {
        Harness harness = Harness.loading();
        harness.startLoading();

        harness.hold(45_000L);
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.inner.cancelled.isEmpty());
        assertEquals(1, harness.inner.requests.size());

        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(1, harness.audio.plays.size());
        assertEquals(1, harness.inner.requests.size());
        assertTrue(harness.inner.cancelled.isEmpty());
        assertFalse(harness.gate.inFlight());
    }

    @Test
    @DisplayName("Async Stable Audio 3 poll stays in flight past 30 s and saves once")
    void asyncPollStaysInFlightPastThirtySecondsAndSavesOnce() {
        Harness harness = Harness.loading();
        harness.startLoading();

        harness.hold(90_000L);
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.inner.cancelled.isEmpty());
        assertEquals(1, harness.inner.requests.size());
        assertTrue(harness.gate.inFlight());

        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();

        assertEquals(1, harness.audio.plays.size());
        assertEquals(1, harness.inner.requests.size());
        assertTrue(harness.inner.cancelled.isEmpty());
    }

    @Test
    @DisplayName("In-flight generation is a failure only after the full HTTP timeout")
    void failureOnlyAfterFullHttpTimeout() {
        Harness harness = Harness.loading();
        harness.startLoading();

        long timeoutMillis = RemoteLimits.GENERATION_TIMEOUT.toMillis();
        harness.hold(timeoutMillis);
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.inner.cancelled.isEmpty());
        assertEquals(1, harness.inner.requests.size());
        assertTrue(harness.gate.inFlight());

        harness.finishWithoutSave();
        harness.observe();

        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertTrue(harness.audio.plays.isEmpty());
        assertEquals(1, harness.inner.requests.size());
        assertFalse(harness.gate.inFlight());
    }

    @Test
    @DisplayName("In-flight poll is a failure only after the bounded poll timeout")
    void failureOnlyAfterBoundedPollTimeout() {
        Harness harness = Harness.loading();
        harness.startLoading();

        harness.hold(POLL_TIMEOUT_MILLIS);
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.inner.cancelled.isEmpty());
        assertEquals(1, harness.inner.requests.size());
        assertTrue(harness.gate.inFlight());

        harness.finishWithoutSave();
        harness.observe();

        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertTrue(harness.audio.plays.isEmpty());
        assertEquals(1, harness.inner.requests.size());
    }

    @Test
    @DisplayName("World leave lets an in-flight request finish and does not re-send it")
    void worldLeaveDoesNotCancelOrResendInFlightGeneration() {
        Harness harness = Harness.loading();
        harness.startLoading();
        harness.hold(10_000L);

        harness.director.endSession();
        harness.finishWarmupWithoutMatch();
        harness.hold(31_000L);

        assertTrue(harness.inner.cancelled.isEmpty(), "world leave must not cancel the in-flight request");
        assertEquals(1, harness.inner.requests.size(), "world leave must not re-send the in-flight request");
        assertTrue(harness.gate.inFlight());

        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();

        assertEquals(1, harness.inner.requests.size());
        assertEquals(1, harness.audio.plays.size());
    }

    @Test
    @DisplayName("Director keeps playing while a background generation stays in flight past 30 s")
    void keepsPlayingWhileBackgroundGenerationIsInFlight() {
        Harness harness = Harness.playingWithBackgroundGeneration();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.audio.plays.isEmpty());

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-combat"));
        harness.enterCombat();
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());

        harness.hold(MusicDirector.COMBAT_GENERATION_WAIT_MILLIS);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("saved-combat", harness.audio.currentTrackId);
        int plays = harness.audio.plays.size();

        harness.hold(31_000L);

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("saved-combat", harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertTrue(harness.gate.inFlight());
    }

    @Test
    @DisplayName("Ambient waits for a 100% eligible generation and plays the new track")
    void ambientWaitsForEligibleGenerationAndPlaysNewTrack() {
        Harness harness = Harness.playingWithBackgroundGeneration();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();

        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.audio.plays.isEmpty(), "saved ambient must not start before generation finishes");
        assertEquals(1, harness.inner.requests.size());
        assertTrue(harness.gate.inFlight());

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-ambient"));
        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(1, harness.audio.plays.size());
        assertEquals("fresh-ambient", harness.audio.plays.get(0).track().id());
        assertFalse(harness.library.played.contains("saved-ambient"));
    }

    @Test
    @DisplayName("Boss waits for a 100% eligible generation and plays the new track")
    void bossWaitsForEligibleGenerationAndPlaysNewTrack() {
        Harness harness = Harness.playingWithBackgroundGeneration();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-ambient"));
        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());

        harness.current = boss();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-boss"));
        harness.hold(ContextStabilizer.BOSS_HOLD_MILLIS);
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertEquals("fresh-ambient", harness.audio.currentTrackId);

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-boss"));
        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("fresh-boss", harness.audio.currentTrackId);
        assertFalse(harness.library.played.contains("saved-boss"));
    }

    @Test
    @DisplayName("Combat waits up to the short cap then falls back without later cutoff")
    void combatWaitTimesOutToSavedTrackWithoutLaterCutoff() {
        Harness harness = Harness.playingWithBackgroundGeneration();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-ambient"));
        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-combat"));
        harness.enterCombat();
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.gate.inFlight());

        harness.hold(MusicDirector.COMBAT_GENERATION_WAIT_MILLIS - 1_000L);
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertEquals("fresh-ambient", harness.audio.currentTrackId);

        harness.hold(1_000L);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("saved-combat", harness.audio.currentTrackId);
        int plays = harness.audio.plays.size();

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "late-combat"));
        harness.finishAndSave();
        harness.hold(5_000L);

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("saved-combat", harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertFalse(harness.library.played.contains("late-combat"));
    }

    @Test
    @DisplayName("A non-default combat generation wait changes when combat falls back")
    void configuredCombatWaitChangesFallbackTime() {
        Harness harness = Harness.playingWithBackgroundGeneration(3_000L);
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-ambient"));
        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-combat"));
        harness.enterCombat();
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());

        harness.hold(2_000L);
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertEquals("fresh-ambient", harness.audio.currentTrackId);

        harness.hold(1_000L);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("saved-combat", harness.audio.currentTrackId);
        assertTrue(harness.gate.inFlight());
    }

    @Test
    @DisplayName("Combat plays the generated track when it finishes inside the wait cap")
    void combatPlaysGeneratedTrackWhenReadyInsideCap() {
        Harness harness = Harness.playingWithBackgroundGeneration();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-ambient"));
        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-combat"));
        harness.enterCombat();
        harness.hold(4_000L);
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-combat"));
        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();

        assertEquals("fresh-combat", harness.audio.currentTrackId);
        assertFalse(harness.library.played.contains("saved-combat"));
    }

    @Test
    @DisplayName("Ambient generation timeout falls back to the saved track")
    void ambientGenerationTimeoutFallsBackToSavedTrack() {
        Harness harness = Harness.playingWithBackgroundGeneration();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());

        harness.hold(MusicDirector.AMBIENT_BOSS_GENERATION_WAIT_MILLIS);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("saved-ambient", harness.audio.currentTrackId);
        assertTrue(harness.gate.inFlight());
    }

    @Test
    @DisplayName("Generation failure falls back immediately to the saved track")
    void generationFailureFallsBackImmediatelyToSavedTrack() {
        Harness harness = Harness.playingWithBackgroundGeneration();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());

        harness.finishWithoutSave();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.observe();
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("saved-ambient", harness.audio.currentTrackId);
        assertEquals(1, harness.inner.requests.size());
    }

    @Test
    @DisplayName("A failed Generation Frequency roll plays the saved track immediately")
    void failedRollPlaysSavedTrackImmediately() {
        Harness harness = Harness.withFrequency(4);
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("saved-ambient", harness.audio.currentTrackId);
        assertTrue(harness.inner.requests.isEmpty());
        assertFalse(harness.gate.lastRequestSent());
    }

    @Test
    @DisplayName("Generation Frequency 0% plays the saved track immediately")
    void zeroFrequencyPlaysSavedTrackImmediately() {
        Harness harness = Harness.withFrequency(0);
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("saved-ambient", harness.audio.currentTrackId);
        assertTrue(harness.inner.requests.isEmpty());
        assertFalse(harness.gate.inFlight());
    }

    @Test
    @DisplayName("Unavailable generation plays the saved track immediately")
    void unavailableGenerationPlaysSavedTrackImmediately() {
        Harness harness = Harness.playingWithBackgroundGeneration();
        harness.inner.availability = GenerationAvailability.UNAVAILABLE;
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("saved-ambient", harness.audio.currentTrackId);
        assertTrue(harness.inner.requests.isEmpty());
    }

    @Test
    @DisplayName("Hourly cap plays the saved track immediately")
    void hourlyCapPlaysSavedTrackImmediately() {
        Harness harness = Harness.capped();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("saved-ambient", harness.audio.currentTrackId);
        assertTrue(harness.inner.requests.isEmpty());
        assertFalse(harness.gate.inFlight());
        assertFalse(harness.gate.lastRequestSent());
    }

    @Test
    @DisplayName("World leave during a generation wait cancels cleanly")
    void worldLeaveDuringWaitCancelsCleanly() {
        Harness harness = Harness.playingWithBackgroundGeneration();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        harness.hold(5_000L);

        harness.director.endSession();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-ambient"));
        harness.finishAndSave();

        assertEquals(MusicDirectorState.IDLE, harness.director.state());
        assertTrue(harness.audio.plays.isEmpty(), "world leave must not start playback");
        assertFalse(harness.director.waitingForEntryDelay());
    }

    @Test
    @DisplayName("Combat during an ambient generation wait cancels the ambient start")
    void combatDuringAmbientWaitCancelsAmbientStart() {
        Harness harness = Harness.playingWithBackgroundGeneration();
        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
        harness.finishWarmupWithMatch();
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-combat"));
        harness.enterCombat();

        assertFalse(harness.library.played.contains("saved-ambient"));
        assertTrue(harness.audio.plays.isEmpty()
                || !"saved-ambient".equals(harness.audio.plays.get(0).track().id()));
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
    }

    private static DirectorSettings continuousGeneration() {
        return new DirectorSettings(
                MusicFrequency.CONTINUOUS,
                TrackLengthPreference.DYNAMIC,
                100,
                1.0,
                0.17,
                0.45,
                0L,
                DirectorSettings.DEFAULT_FADE_OUT_MILLIS,
                DirectorSettings.DEFAULT_COMBAT_GENERATION_WAIT_MILLIS,
                DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS,
                DirectorSettings.DEFAULT_COMBAT_LOOP_CAP,
                DirectorSettings.DEFAULT_COMBAT_REENTRY_COOLDOWN_MILLIS,
                DirectorSettings.DEFAULT_COMBAT_MARATHON_MILLIS,
                DirectorSettings.DEFAULT_COMBAT_MARATHON_BREATHER_MILLIS,
                DirectorSettings.AUTO_FADE_IN_MILLIS);
    }

    private static ContextSnapshot nether() {
        return Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .build();
    }

    private static ContextSnapshot boss() {
        return Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .bossBarVisible(true)
                .build();
    }

    private static final class Harness {
        final MutableClock clock = new MutableClock(0L);
        final FakeTrackLibrary library = new FakeTrackLibrary();
        final FakeAudioPlayback audio = new FakeAudioPlayback();
        final RecordingGeneration inner = new RecordingGeneration();
        final LastMatch match = new LastMatch();
        final GenerationBudgetGate gate;
        final MusicDirector director;
        ContextSnapshot current = nether();

        private Harness(boolean matchAvailable) {
            this(matchAvailable, 100, innerPort -> innerPort, DirectorSettings.DEFAULT_COMBAT_GENERATION_WAIT_MILLIS);
        }

        private Harness(boolean matchAvailable, int frequency, PortWrap wrap) {
            this(matchAvailable, frequency, wrap, DirectorSettings.DEFAULT_COMBAT_GENERATION_WAIT_MILLIS);
        }

        private Harness(boolean matchAvailable, int frequency, PortWrap wrap, long combatWaitMillis) {
            library.matchAvailable = matchAvailable;
            inner.availability = GenerationAvailability.AVAILABLE;
            match.playable = matchAvailable;
            GenerationPort gatedInner = wrap.wrap(inner);
            gate = new GenerationBudgetGate(
                    gatedInner,
                    SeededRandom.of(GATE_SEED),
                    () -> frequency,
                    match);
            director = new MusicDirector(
                    clock,
                    SeededRandom.of(SEED),
                    library,
                    audio,
                    gate,
                    continuousGeneration()
                            .withGenerationFrequency(frequency)
                            .withCombatGenerationWaitMillis(combatWaitMillis));
        }

        static Harness loading() {
            return new Harness(false);
        }

        static Harness playingWithBackgroundGeneration() {
            return new Harness(true);
        }

        static Harness playingWithBackgroundGeneration(long combatWaitMillis) {
            return new Harness(true, 100, innerPort -> innerPort, combatWaitMillis);
        }

        static Harness withFrequency(int frequency) {
            return new Harness(true, frequency, innerPort -> innerPort);
        }

        static Harness capped() {
            return new Harness(true, 100, innerPort -> {
                ByokHourlyGenerationCap cap = new ByokHourlyGenerationCap(innerPort, Clock.systemUTC(), () -> 0);
                return cap;
            });
        }

        void startLoading() {
            finishWarmupWithoutMatch();
            assertEquals(MusicDirectorState.LOADING_OR_GENERATING, director.state());
            assertEquals(1, inner.requests.size());
            assertTrue(gate.inFlight());
        }

        void finishWarmupWithoutMatch() {
            library.matchAvailable = false;
            match.playable = false;
            observe();
            hold(DirectorSettings.DEFAULT_WARMUP_MILLIS);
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
            String requestId = inner.lastRequestId();
            library.matchAvailable = true;
            match.playable = true;
            gate.complete(requestId);
        }

        void finishWithoutSave() {
            gate.complete(inner.lastRequestId());
        }

        void enterCombat() {
            current = Snapshots.builder()
                    .dimension("the_nether")
                    .biomeId("minecraft:nether_wastes")
                    .lastDamageTakenMillis(clock.millis())
                    .hostileNearby()
                    .build();
            observe();
        }
    }

    @FunctionalInterface
    private interface PortWrap {
        GenerationPort wrap(GenerationPort inner);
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
        final List<TrackRequest> requests = new ArrayList<>();
        final List<String> requestIds = new ArrayList<>();
        final List<String> cancelled = new ArrayList<>();

        String lastRequestId() {
            if (requestIds.isEmpty()) {
                return null;
            }
            return requestIds.get(requestIds.size() - 1);
        }

        @Override
        public GenerationAvailability availability() {
            return availability;
        }

        @Override
        public void requestAsync(TrackRequest request, String requestId) {
            requests.add(request);
            requestIds.add(requestId);
        }

        @Override
        public void cancel(String requestId) {
            cancelled.add(requestId);
        }
    }
}
