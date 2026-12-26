package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.ContextStabilizer;

/**
 * Live combat music still reads nearby hostile counts from client-safe signals.
 * The gatherer must keep that field populated without calling {@code getTarget}.
 */
class LiveCombatTargetingRegressionTest {

    private static final long SEED = 7L;

    @Test
    @DisplayName("Five nearby hostiles keep ordinary live combat music working")
    void fiveNearbyHostilesEnterLiveCombat() {
        MutableClock clock = new MutableClock(0L);
        ContextStabilizer stabilizer = new ContextStabilizer(clock, new Random(SEED));
        stabilizer.tick(plains(0, Double.POSITIVE_INFINITY, -1L, 0));

        ContextSnapshot hostiles = plains(5, 8.0, -1L, 5);
        stabilizer.tick(hostiles);
        hold(stabilizer, clock, hostiles, 5_000L);
        assertFalse(stabilizer.inCombat());

        hold(stabilizer, clock, hostiles, 1_000L);
        assertTrue(stabilizer.inCombat());
    }

    @Test
    @DisplayName("No nearby hostiles does not invent live combat")
    void noHostilesStayOutOfLiveCombat() {
        MutableClock clock = new MutableClock(0L);
        ContextStabilizer stabilizer = new ContextStabilizer(clock, new Random(SEED));
        stabilizer.tick(plains(0, Double.POSITIVE_INFINITY, -1L, 0));

        ContextSnapshot quiet = plains(0, Double.POSITIVE_INFINITY, -1L, 0);
        hold(stabilizer, clock, quiet, 6_000L);
        assertFalse(stabilizer.inCombat());
    }

    @Test
    @DisplayName("Gatherer feeds live combat from nearby hostiles and does not call getTarget")
    void gathererKeepsLiveCombatWithoutGetTarget() throws Exception {
        String gatherer = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/MinecraftGameStateGatherer.java"));

        assertFalse(gatherer.contains(".getTarget("));
        assertTrue(gatherer.contains("HostileProximity"));
        assertTrue(gatherer.contains("ClientHostileLos"));
        assertTrue(gatherer.contains("nearbyHostileMobCount"));
    }

    private static void hold(
            ContextStabilizer stabilizer, MutableClock clock, ContextSnapshot snapshot, long durationMillis) {
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            clock.advance(step);
            stabilizer.tick(snapshot);
            remaining -= step;
        }
    }

    private static ContextSnapshot plains(
            int nearbyHostileCount,
            double nearestHostileDistance,
            long lastDamageTakenMillis,
            int visibleHostileCountWithin12) {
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
                lastDamageTakenMillis,
                -1L,
                nearbyHostileCount,
                nearestHostileDistance,
                false,
                false,
                List.of(),
                true,
                false,
                "SURFACE",
                "",
                0.8f,
                "",
                false,
                false,
                false,
                visibleHostileCountWithin12);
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
}
