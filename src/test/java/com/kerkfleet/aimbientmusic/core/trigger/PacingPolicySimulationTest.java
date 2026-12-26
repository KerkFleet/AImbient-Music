package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fixed-seed, fake-clock Balanced pacing simulation.
 */
class PacingPolicySimulationTest {

    private static final long SEED = 42L;
    private static final long SESSION_MILLIS = 3L * 60L * 60L * 1_000L;

    @Test
    @DisplayName("Balanced multi-hour session lands at 50-60% uptime and 12-18 tracks/hr")
    void balancedSessionHitsUptimeAndTrackRate() {
        SimulationResult result = simulate(SEED);
        assertTrue(result.uptime >= 0.50 && result.uptime <= 0.60, "uptime " + result.uptime);
        assertTrue(
                result.tracksPerHour >= 12.0 && result.tracksPerHour <= 18.0,
                "tracks/hr " + result.tracksPerHour);
    }

    @Test
    @DisplayName("Same seed produces the same Balanced simulation")
    void sameSeedSameSimulation() {
        SimulationResult first = simulate(SEED);
        SimulationResult second = simulate(SEED);
        assertEquals(first.tracksStarted, second.tracksStarted);
        assertEquals(first.playingMillis, second.playingMillis);
    }

    static SimulationResult simulate(long seed) {
        DirectorHarness harness = new DirectorHarness(seed);
        harness.observe(Snapshots.plains());
        long playingMillis = 0L;
        int tracksStarted = 0;
        long remainingPlay = 0L;
        String playingId = null;
        long elapsed = 0L;
        while (elapsed < SESSION_MILLIS) {
            harness.clock.advance(1_000L);
            harness.observe(Snapshots.plains());
            elapsed += 1_000L;
            if (harness.director.waitingForEntryDelay()) {
                continue;
            }
            if (!harness.audio.plays.isEmpty()) {
                String currentId = harness.audio.plays.get(harness.audio.plays.size() - 1).track().id();
                if (playingId == null || !playingId.equals(currentId)) {
                    if (harness.audio.currentTrackId != null) {
                        playingId = currentId;
                        remainingPlay = harness.audio.plays.get(harness.audio.plays.size() - 1)
                                .track()
                                .durationMillis();
                        tracksStarted++;
                    }
                }
            }
            if (remainingPlay > 0L && harness.audio.currentTrackId != null) {
                playingMillis += 1_000L;
                remainingPlay -= 1_000L;
                if (remainingPlay <= 0L) {
                    harness.audio.finishCurrent();
                    harness.observe(Snapshots.plains());
                    playingId = null;
                }
            }
        }
        double hours = SESSION_MILLIS / 3_600_000.0;
        return new SimulationResult(
                playingMillis / (double) SESSION_MILLIS,
                tracksStarted / hours,
                tracksStarted,
                playingMillis);
    }

    record SimulationResult(double uptime, double tracksPerHour, int tracksStarted, long playingMillis) {
    }
}
