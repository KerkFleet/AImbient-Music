package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.generation.GenerationBudgetGate;
import com.kerkfleet.aimbientmusic.generation.PlayableMatchSignal;

/**
 * Soft triggers during a generation wait keep waiting. Fake clocks and fixed
 * seeds reproduce the 8 s playtest window. Generation stays on a fake port.
 */
class MusicDirectorGenerationWaitSoftTriggerTest {

    private static final long SEED = 51L;
    private static final long GATE_SEED = 26L;
    private static final long PLAYTEST_WINDOW_MILLIS = 8_000L;

    @Test
    @DisplayName("Regression: activity change during a generation wait does not play the saved match")
    void activityChangeDuringWaitKeepsWaitingThenPlaysGenerated() {
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            Harness harness = Harness.waitingWithSavedMatch();
            long waitStarted = harness.clock.millis();
            int requests = harness.inner.requests.size();

            harness.fireActivityChange();
            harness.completeEntryDelay();

            assertTrue(harness.clock.millis() - waitStarted <= PLAYTEST_WINDOW_MILLIS,
                    "soft trigger must settle inside the 8 s playtest window");
            assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
            assertTrue(harness.audio.plays.isEmpty(), "saved match must not play during the wait");
            assertFalse(harness.library.played.contains("saved-ambient"));
            assertEquals(requests, harness.inner.requests.size());
            assertTrue(harness.gate.inFlight());

            harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-ambient"));
            harness.finishAndSave();
            harness.observe();
            harness.completeEntryDelay();

            assertEquals(MusicDirectorState.PLAYING, harness.director.state());
            assertEquals("fresh-ambient", harness.audio.currentTrackId);
            assertFalse(harness.library.played.contains("saved-ambient"));
            assertEquals(requests, harness.inner.requests.size());
            String captured = logs.joined();
            assertTrue(captured.contains(
                    "INFO:Playback start track=fresh-ambient lane=AMBIENT source=generated"), captured);
            assertFalse(captured.contains("source=saved"), captured);
        }
    }

    @Test
    @DisplayName("Biome change during a generation wait does not play the saved match")
    void biomeChangeDuringWaitKeepsWaitingThenPlaysGenerated() {
        Harness harness = Harness.waitingWithSavedMatch();
        int requests = harness.inner.requests.size();

        harness.fireBiomeChange();
        harness.completeEntryDelay();

        assertEquals("minecraft:soul_sand_valley", harness.director.settled().biomeId());
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.audio.plays.isEmpty(), "saved match must not play during the wait");
        assertEquals(requests, harness.inner.requests.size());

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-ambient"));
        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();

        assertEquals("fresh-ambient", harness.audio.currentTrackId);
        assertEquals(requests, harness.inner.requests.size());
        assertFalse(harness.library.played.contains("saved-ambient"));
    }

    @Test
    @DisplayName("Underground change during a generation wait does not play the saved match")
    void undergroundChangeDuringWaitKeepsWaitingThenPlaysGenerated() {
        Harness harness = Harness.waitingWithSavedMatch();
        int requests = harness.inner.requests.size();

        harness.fireUndergroundChange();
        harness.completeEntryDelay();

        assertTrue(harness.director.settled().underground());
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.audio.plays.isEmpty(), "saved match must not play during the wait");
        assertEquals(requests, harness.inner.requests.size());

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "fresh-ambient"));
        harness.finishAndSave();
        harness.observe();
        harness.completeEntryDelay();

        assertEquals("fresh-ambient", harness.audio.currentTrackId);
        assertEquals(requests, harness.inner.requests.size());
        assertFalse(harness.library.played.contains("saved-ambient"));
    }

    @Test
    @DisplayName("Timeout after a soft trigger still plays the saved fallback")
    void timeoutAfterSoftTriggerPlaysSavedFallback() {
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            Harness harness = Harness.waitingWithSavedMatch();
            int requests = harness.inner.requests.size();
            long waitStarted = harness.clock.millis();

            harness.fireActivityChange();
            harness.completeEntryDelay();
            assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
            assertTrue(harness.audio.plays.isEmpty());

            long elapsed = harness.clock.millis() - waitStarted;
            long remaining = MusicDirector.AMBIENT_BOSS_GENERATION_WAIT_MILLIS - elapsed;
            if (remaining > 0L) {
                harness.hold(remaining);
            }
            harness.completeEntryDelay();

            assertEquals(MusicDirectorState.PLAYING, harness.director.state());
            assertEquals("saved-ambient", harness.audio.currentTrackId);
            assertEquals(requests, harness.inner.requests.size());
            assertTrue(harness.gate.inFlight());
            String captured = logs.joined();
            assertTrue(captured.contains("INFO:Generation wait timeout fallback track=saved-ambient"),
                    captured);
            assertTrue(captured.contains(
                    "INFO:Playback start track=saved-ambient lane=AMBIENT source=saved"), captured);
        }
    }

    @Test
    @DisplayName("Combat during a generation wait still cancels the ambient start")
    void combatDuringWaitKeepsCurrentHardTriggerBehavior() {
        Harness harness = Harness.waitingWithSavedMatch();

        harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-combat"));
        harness.enterCombat();

        assertFalse(harness.library.played.contains("saved-ambient"));
        assertTrue(harness.audio.plays.isEmpty()
                || !"saved-ambient".equals(harness.audio.plays.get(0).track().id()));
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
    }

    @Test
    @DisplayName("Soft trigger during a no-match generation wait keeps waiting")
    void noMatchWaitIgnoresSoftTrigger() {
        Harness harness = Harness.waitingWithoutMatch();
        int requests = harness.inner.requests.size();

        harness.fireActivityChange();

        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.audio.plays.isEmpty());
        assertEquals(requests, harness.inner.requests.size());
        assertTrue(harness.gate.inFlight());
    }

    private static DirectorSettings continuousGeneration() {
        return new DirectorSettings(
                MusicFrequency.CONTINUOUS,
                TrackLengthPreference.DYNAMIC,
                100,
                1.0,
                0.17,
                0.45,
                DirectorSettings.DEFAULT_WARMUP_MILLIS,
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

        static Harness waitingWithSavedMatch() {
            Harness harness = new Harness(true);
            harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
            harness.finishWarmupWithMatch();
            assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
            assertTrue(harness.audio.plays.isEmpty());
            assertEquals(1, harness.inner.requests.size());
            harness.library.setNextTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "saved-ambient"));
            return harness;
        }

        static Harness waitingWithoutMatch() {
            Harness harness = new Harness(false);
            harness.finishWarmupWithoutMatch();
            assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
            assertEquals(1, harness.inner.requests.size());
            return harness;
        }

        void finishWarmupWithMatch() {
            library.matchAvailable = true;
            match.playable = true;
            observe();
            hold(DirectorSettings.DEFAULT_WARMUP_MILLIS);
        }

        void finishWarmupWithoutMatch() {
            library.matchAvailable = false;
            match.playable = false;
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

        void fireActivityChange() {
            current = Snapshots.builder()
                    .dimension("the_nether")
                    .biomeId("minecraft:nether_wastes")
                    .activity("mining")
                    .build();
            holdUntil(() -> "mining".equals(director.settled().activity()), 8_000L);
        }

        void fireBiomeChange() {
            current = Snapshots.builder()
                    .dimension("the_nether")
                    .biomeId("minecraft:soul_sand_valley")
                    .build();
            holdUntil(() -> "minecraft:soul_sand_valley".equals(director.settled().biomeId()), 20_000L);
        }

        void fireUndergroundChange() {
            current = Snapshots.builder()
                    .dimension("the_nether")
                    .biomeId("minecraft:nether_wastes")
                    .underground(true)
                    .build();
            holdUntil(() -> director.settled().underground(), 12_000L);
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

        private void holdUntil(BooleanSupplier done, long limitMillis) {
            long held = 0L;
            observe();
            while (!done.getAsBoolean() && held < limitMillis) {
                hold(1_000L);
                held += 1_000L;
            }
            assertTrue(done.getAsBoolean(), "context did not settle within " + limitMillis + " ms");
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
