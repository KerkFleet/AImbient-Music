package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;

/**
 * Fake-clock tests for the 12 s unpaused world-join warm-up.
 */
class MusicDirectorWarmupTest {

    private static final long SEED = 13L;

    @Test
    @DisplayName("No trigger fires before 12 s unpaused after session start")
    void noTriggerBeforeTwelveUnpausedSeconds() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.library.matchAvailable = true;
        harness.observe(Snapshots.plains());
        harness.hold(Snapshots.plains(), 11_000L);

        assertEquals(MusicDirectorState.IDLE, harness.director.state());
        assertTrue(harness.audio.plays.isEmpty());
        assertEquals(0, harness.library.selectCount);
    }

    @Test
    @DisplayName("Paused time does not count toward warm-up")
    void pausedTimeDoesNotCountTowardWarmup() {
        DirectorHarness harness = new DirectorHarness(SEED);
        ContextSnapshot paused = Snapshots.builder().paused(true).build();

        harness.observe(Snapshots.plains());
        harness.hold(paused, 20_000L);
        assertTrue(harness.director.warmupElapsedMillis() < DirectorSettings.DEFAULT_WARMUP_MILLIS);
        assertTrue(harness.audio.plays.isEmpty());

        harness.hold(Snapshots.plains(), 11_000L);
        assertTrue(harness.audio.plays.isEmpty());

        harness.hold(Snapshots.plains(), 2_000L);
        harness.completeEntryDelay();
        assertTrue(harness.director.state() == MusicDirectorState.PLAYING
                || !harness.audio.plays.isEmpty()
                || harness.director.waitingForEntryDelay());
    }

    @Test
    @DisplayName("NoGeneration stays unused during warm-up")
    void warmupDoesNotCallGeneration() {
        MutableClock clock = new MutableClock(0L);
        FakeTrackLibrary library = new FakeTrackLibrary();
        FakeAudioPlayback audio = new FakeAudioPlayback();
        MusicDirector director = new MusicDirector(
                clock, SeededRandom.of(SEED), library, audio, new NoGeneration(),
                DirectorSettings.defaults());
        director.onTick(Snapshots.plains());
        clock.advance(5_000L);
        director.onTick(Snapshots.plains());
        assertEquals(MusicDirectorState.IDLE, director.state());
    }
}
