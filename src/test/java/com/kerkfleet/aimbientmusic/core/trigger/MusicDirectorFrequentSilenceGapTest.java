package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalInt;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.generation.GenerationBudgetGate;
import com.kerkfleet.aimbientmusic.generation.PlayableMatchSignal;

/**
 * Frequent-mode silence gaps, including a frequency change during cooldown.
 * Fake clocks and fixed seeds.
 */
class MusicDirectorFrequentSilenceGapTest {

    private static final long SWITCH_SEED = 3L;
    private static final long FREQUENT_SEED = 17L;
    private static final long WAIT_SEED = 19L;
    private static final long GATE_SEED = 26L;
    private static final long SWITCH_AFTER_MILLIS = 36_000L;

    @Test
    @DisplayName("Regression: a Music Frequency change during cooldown takes effect")
    void frequencyChangeDuringCooldownTakesEffect() {
        DirectorHarness harness = playing(SWITCH_SEED, MusicFrequency.SPARSE);
        harness.finishCurrentTrack();
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        long sparseGap = harness.director.cooldownDurationMillis();
        assertTrue(
                sparseGap > PacingPolicy.maximumGapMillis(MusicFrequency.FREQUENT),
                "sparse gap " + sparseGap);

        harness.holdCurrent(SWITCH_AFTER_MILLIS);
        harness.director.updateSettings(libraryOnly(MusicFrequency.FREQUENT));
        harness.observe(harness.current);

        assertEquals(MusicFrequency.FREQUENT, harness.director.settings().musicFrequency());
        long frequentGap = harness.director.cooldownDurationMillis();
        long cap = PacingPolicy.maximumGapMillis(MusicFrequency.FREQUENT);
        assertTrue(frequentGap <= cap, "redrawn gap " + frequentGap);

        long waited = 0L;
        if (harness.director.state() == MusicDirectorState.COOLDOWN) {
            assertEquals(SWITCH_AFTER_MILLIS, harness.director.cooldownElapsedMillis());
            while (harness.director.state() == MusicDirectorState.COOLDOWN && waited < cap) {
                harness.holdCurrent(1_000L);
                waited += 1_000L;
            }
        }
        assertTrue(
                harness.director.state() != MusicDirectorState.COOLDOWN,
                "frequent cooldown still running after " + waited + " ms");
        assertTrue(
                SWITCH_AFTER_MILLIS + waited <= cap,
                "silence " + (SWITCH_AFTER_MILLIS + waited) + " exceeded frequent maximum");
    }

    @Test
    @DisplayName("Frequent silence gaps stay within the frequent maximum")
    void frequentGapsStayWithinMaximum() {
        long maximum = PacingPolicy.maximumGapMillis(MusicFrequency.FREQUENT);
        PacingPolicy policy = new PacingPolicy(SeededRandom.of(FREQUENT_SEED));
        for (int i = 0; i < 2_000; i++) {
            long gap = policy.drawSilenceGapMillis(MusicFrequency.FREQUENT);
            assertTrue(gap <= maximum, "draw " + gap);
        }

        DirectorHarness harness = playing(FREQUENT_SEED, MusicFrequency.FREQUENT);
        harness.finishCurrentTrack();
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        long drawn = harness.director.cooldownDurationMillis();
        assertTrue(drawn <= maximum, "director gap " + drawn);

        long waited = 0L;
        while (harness.director.state() == MusicDirectorState.COOLDOWN && waited <= maximum) {
            harness.holdCurrent(1_000L);
            waited += 1_000L;
        }
        assertTrue(waited <= maximum, "cooldown lasted " + waited);
        assertTrue(harness.director.state() != MusicDirectorState.COOLDOWN);
    }

    @Test
    @DisplayName("Paused time is not counted toward a frequent silence gap")
    void pausedTimeDoesNotCountTowardFrequentGap() {
        DirectorHarness harness = playing(FREQUENT_SEED, MusicFrequency.FREQUENT);
        harness.finishCurrentTrack();
        harness.holdCurrent(5_000L);
        long elapsed = harness.director.cooldownElapsedMillis();
        harness.hold(Snapshots.builder().paused(true).build(), 40_000L);
        assertEquals(elapsed, harness.director.cooldownElapsedMillis());
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
    }

    @Test
    @DisplayName("Frequent gap plus generation wait stays within the allowed silence")
    void frequentGapPlusGenerationWaitStaysWithinLimit() {
        WaitHarness harness = WaitHarness.frequent();
        harness.finishWarmupWithMatch();
        harness.hold(MusicDirector.AMBIENT_BOSS_GENERATION_WAIT_MILLIS);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());

        harness.audio.finishCurrent();
        harness.observe();
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        long drawn = harness.director.cooldownDurationMillis();
        long maximum = PacingPolicy.maximumGapMillis(MusicFrequency.FREQUENT);
        assertTrue(drawn <= maximum, "director gap " + drawn);

        long silence = 0L;
        long cap = maximum + MusicDirector.AMBIENT_BOSS_GENERATION_WAIT_MILLIS
                + MusicDirector.AMBIENT_DELAY_MAX_MILLIS;
        while (harness.audio.plays.size() < 2 && silence <= cap) {
            harness.hold(1_000L);
            silence += 1_000L;
        }
        harness.completeEntryDelay();
        assertTrue(harness.audio.plays.size() >= 2, "next ambient did not start");
        assertTrue(silence <= cap, "silence " + silence + " exceeded " + cap);
        assertTrue(
                drawn + MusicDirector.AMBIENT_BOSS_GENERATION_WAIT_MILLIS
                        <= maximum + MusicDirector.AMBIENT_BOSS_GENERATION_WAIT_MILLIS);
    }

    private static DirectorHarness playing(long seed, MusicFrequency frequency) {
        DirectorHarness harness = new DirectorHarness(seed, libraryOnly(frequency));
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }

    private static DirectorSettings libraryOnly(MusicFrequency frequency) {
        return DirectorSettings.defaults()
                .withMusicFrequency(frequency)
                .withGenerationFrequency(0);
    }

    private static final class WaitHarness {
        final MutableClock clock = new MutableClock(0L);
        final FakeTrackLibrary library = new FakeTrackLibrary();
        final FakeAudioPlayback audio = new FakeAudioPlayback();
        final RecordingGeneration inner = new RecordingGeneration();
        final LastMatch match = new LastMatch();
        final GenerationBudgetGate gate;
        final MusicDirector director;

        private WaitHarness() {
            library.matchAvailable = true;
            inner.availability = GenerationAvailability.AVAILABLE;
            match.playable = true;
            gate = new GenerationBudgetGate(inner, SeededRandom.of(GATE_SEED), () -> 100, match);
            director = new MusicDirector(
                    clock,
                    SeededRandom.of(WAIT_SEED),
                    library,
                    audio,
                    gate,
                    DirectorSettings.defaults()
                            .withMusicFrequency(MusicFrequency.FREQUENT)
                            .withGenerationFrequency(100));
        }

        static WaitHarness frequent() {
            return new WaitHarness();
        }

        void finishWarmupWithMatch() {
            observe();
            hold(DirectorSettings.DEFAULT_WARMUP_MILLIS);
        }

        void observe() {
            match.playable = library.matchAvailable;
            director.onTick(Snapshots.plains());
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
            // Fake generation has nothing to cancel.
        }
    }
}
