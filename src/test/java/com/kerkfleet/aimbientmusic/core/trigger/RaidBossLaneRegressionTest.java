package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;

/**
 * A visible raid boss bar still selects the boss lane.
 */
class RaidBossLaneRegressionTest {

    private static final long SEED = 44L;

    @Test
    @DisplayName("A visible raid boss bar starts boss music")
    void raidBossBarSelectsBossLane() {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS));
        harness.finishWarmup();
        harness.completeEntryDelay();

        ContextSnapshot raid = Snapshots.builder().bossBarVisible(true).build();
        assertTrue(raid.bossSignalPresent());
        harness.observe(raid);
        harness.hold(raid, ContextStabilizer.BOSS_HOLD_MILLIS);
        harness.completeEntryDelay();

        assertEquals(PlaybackPriority.BOSS, lastPriority(harness));
        assertEquals(8_000L, ContextStabilizer.BOSS_EXIT_QUIET_MILLIS);
    }

    private static PlaybackPriority lastPriority(DirectorHarness harness) {
        return harness.library.requests.get(harness.library.requests.size() - 1).priority();
    }
}
