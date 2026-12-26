package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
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
        harness.finishWarmupWithMatch();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(1, harness.inner.requests.size());

        harness.hold(31_000L);

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.inner.cancelled.isEmpty());
        assertEquals(1, harness.inner.requests.size());
        assertTrue(harness.gate.inFlight());
        assertFalse(harness.audio.plays.isEmpty());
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
                DirectorSettings.DEFAULT_FADE_OUT_MILLIS);
    }

    private static ContextSnapshot nether() {
        return Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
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
            library.matchAvailable = matchAvailable;
            inner.availability = GenerationAvailability.AVAILABLE;
            match.playable = matchAvailable;
            gate = new GenerationBudgetGate(
                    inner,
                    SeededRandom.of(GATE_SEED),
                    () -> 100,
                    match);
            director = new MusicDirector(
                    clock,
                    SeededRandom.of(SEED),
                    library,
                    audio,
                    gate,
                    continuousGeneration());
        }

        static Harness loading() {
            return new Harness(false);
        }

        static Harness playingWithBackgroundGeneration() {
            return new Harness(true);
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
