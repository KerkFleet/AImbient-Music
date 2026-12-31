package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

import com.kerkfleet.aimbientmusic.client.trigger.ClientContextAdapter;
import com.kerkfleet.aimbientmusic.client.trigger.ClientContextSource;
import com.kerkfleet.aimbientmusic.client.trigger.RawClientObservation;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.ContextStabilizer;
import com.kerkfleet.aimbientmusic.core.trigger.StabilizedTrigger;

/**
 * Survival combat on Forge 1.20.1 never updates LocalPlayer hurt timestamps.
 * Two nearby zombies that damage the player must still flip {@code inCombat}.
 */
class ClientSurvivalCombatRegressionTest {

    private static final long SEED = 11L;

    @Test
    @DisplayName("Two zombies damaging the player flip inCombat even when hurt timestamps stay unset")
    void twoZombiesDamagingPlayerEnterCombatWithoutHurtTimestamps() {
        ClientCombatMemory memory = new ClientCombatMemory();
        memory.observePlayer(0L, 20.0f, false, 0, 0, 40);
        assertEquals(-1L, EntityTickTimes.millisSince(0, 40));
        assertEquals(-1L, memory.millisSinceDamageTaken(0L));

        memory.observePlayer(1_000L, 17.0f, true, 0, 0, 60);
        long sinceHit = memory.millisSinceDamageTaken(1_000L);
        assertEquals(0L, sinceHit);

        MutableClock clock = new MutableClock(1_000L);
        FakeSource source = new FakeSource();
        source.observation = survival(20.0f, -1L, 2, 6.0, 0);
        ClientContextAdapter adapter = new ClientContextAdapter(source, clock);
        ContextStabilizer stabilizer = new ContextStabilizer(clock, new Random(SEED));
        stabilizer.tick(adapter.capture().orElseThrow());
        assertFalse(stabilizer.inCombat());

        source.observation = survival(17.0f, sinceHit, 2, 6.0, 2);
        ContextSnapshot fighting = adapter.capture().orElseThrow();
        assertEquals(2, fighting.nearbyHostileCount());
        assertEquals(2, fighting.countingAggroMobCount());
        assertEquals(clock.millis(), fighting.lastDamageTakenMillis());

        var tick = stabilizer.tick(fighting);
        assertTrue(stabilizer.inCombat());
        assertTrue(tick.triggers().contains(StabilizedTrigger.COMBAT_START));
        assertTrue(tick.inCombat());
    }

    @Test
    @DisplayName("Combat ends after last-damage source expires and the hostiles leave")
    void combatEndsAfterLastDamageSourceExpiresAndHostilesLeave() {
        ClientCombatMemory memory = new ClientCombatMemory();
        memory.observePlayer(0L, 20.0f, false, 0, 0, 40);
        memory.observePlayer(1_000L, 17.0f, true, 0, 0, 60);
        assertEquals(0L, memory.millisSinceDamageTaken(1_000L));

        // getLastDamageSource stays set for 40 ticks (2 s), then clears.
        memory.observePlayer(2_000L, 17.0f, true, 0, 0, 80);
        memory.observePlayer(3_000L, 17.0f, false, 0, 0, 100);
        assertEquals(1_000L, memory.millisSinceDamageTaken(3_000L));

        MutableClock clock = new MutableClock(3_000L);
        FakeSource source = new FakeSource();
        ClientContextAdapter adapter = new ClientContextAdapter(source, clock);
        ContextStabilizer stabilizer = new ContextStabilizer(clock, new Random(SEED));
        source.observation = survival(17.0f, memory.millisSinceDamageTaken(3_000L), 2, 6.0, 2);
        stabilizer.tick(adapter.capture().orElseThrow());
        source.observation = survival(17.0f, memory.millisSinceDamageTaken(3_000L), 2, 6.0, 2);
        stabilizer.tick(adapter.capture().orElseThrow());
        assertTrue(stabilizer.inCombat());

        source.observation = survival(17.0f, -1L, 0, Double.POSITIVE_INFINITY, 0);
        hold(stabilizer, clock, adapter, 4_900L);
        assertTrue(stabilizer.inCombat());

        hold(stabilizer, clock, adapter, 100L);
        assertFalse(stabilizer.inCombat());
    }

    @Test
    @DisplayName("Combat ends after the quiet window once the zombies are gone")
    void combatEndsAfterQuietReturn() {
        MutableClock clock = new MutableClock(0L);
        FakeSource source = new FakeSource();
        ClientContextAdapter adapter = new ClientContextAdapter(source, clock);
        ContextStabilizer stabilizer = new ContextStabilizer(clock, new Random(SEED));
        source.observation = survival(20.0f, -1L, 0, Double.POSITIVE_INFINITY, 0);
        stabilizer.tick(adapter.capture().orElseThrow());

        source.observation = survival(17.0f, 0L, 2, 6.0, 2);
        stabilizer.tick(adapter.capture().orElseThrow());
        assertTrue(stabilizer.inCombat());

        source.observation = survival(17.0f, -1L, 0, Double.POSITIVE_INFINITY, 0);
        hold(stabilizer, clock, adapter, 4_900L);
        assertTrue(stabilizer.inCombat());

        hold(stabilizer, clock, adapter, 100L);
        assertFalse(stabilizer.inCombat());
    }

    @Test
    @DisplayName("Gatherer uses client health and last-damage source instead of hurt timestamps alone")
    void gathererUsesClientSafeCombatSignals() throws Exception {
        String gatherer = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/MinecraftGameStateGatherer.java"));
        String memory = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gather/ClientCombatMemory.java"));

        assertTrue(gatherer.contains("ClientCombatMemory"));
        assertTrue(gatherer.contains("getLastDamageSource()"));
        assertTrue(gatherer.contains("observePlayerCombat"));
        assertTrue(gatherer.contains("observeHostile"));
        assertFalse(gatherer.contains(".getTarget("));
        assertTrue(memory.contains("health + 0.001f < lastHealth"));
        assertFalse(memory.contains("LivingHurtEvent"));
    }

    private static void hold(
            ContextStabilizer stabilizer,
            MutableClock clock,
            ClientContextAdapter adapter,
            long durationMillis) {
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            clock.advance(step);
            stabilizer.tick(adapter.capture().orElseThrow());
            remaining -= step;
        }
    }

    private static RawClientObservation survival(
            float health,
            long timeSinceLastDamage,
            int hostiles,
            double nearest,
            int countingAggro) {
        return new RawClientObservation(
                true,
                "minecraft:overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                64,
                4,
                true,
                false,
                18000L,
                false,
                false,
                0.8f,
                "exploring",
                false,
                false,
                health,
                20.0f,
                timeSinceLastDamage,
                -1L,
                hostiles,
                nearest,
                false,
                false,
                List.of(),
                true,
                false,
                "SURFACE",
                "",
                "none",
                false,
                false,
                false,
                0,
                countingAggro);
    }

    private static final class FakeSource implements ClientContextSource {
        RawClientObservation observation = RawClientObservation.unavailable();

        @Override
        public boolean playerAndLevelPresent() {
            return observation != null && observation.playerAndLevelPresent();
        }

        @Override
        public RawClientObservation read() {
            return observation;
        }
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
