package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fake-clock tests for gated combat entry and exit.
 */
class ContextStabilizerCombatGateTest {

    @Test
    @DisplayName("A stray hit without a nearby hostile does not enter combat")
    void strayHitWithoutHostileDoesNotEnterCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        harness.observe(Snapshots.plains());

        ContextSnapshot strayHit = Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .noHostile()
                .build();
        harness.observe(strayHit);
        harness.hold(strayHit, 3_000L);

        assertFalse(harness.stabilizer.inCombat());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_START));
    }

    @Test
    @DisplayName("Sustained damage plus a nearby hostile enters combat")
    void damageAndNearbyHostileEntersCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        harness.observe(Snapshots.plains());

        ContextSnapshot fighting = Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build();
        harness.observe(fighting);

        assertTrue(harness.stabilizer.inCombat());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_START));
    }

    @Test
    @DisplayName("A hostile nearby for 5 s enters combat")
    void hostileNearbyForFiveSecondsEntersCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        ContextSnapshot hostile = Snapshots.builder().hostileNearby().build();

        harness.observe(Snapshots.plains());
        harness.hold(hostile, 4_000L);
        assertFalse(harness.stabilizer.inCombat());

        harness.hold(hostile, 1_000L);
        assertTrue(harness.stabilizer.inCombat());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_START));
    }

    @Test
    @DisplayName("Combat exits after 8 s with no damage and no nearby hostile")
    void combatExitsAfterEightSecondsQuiet() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        harness.observe(Snapshots.plains());
        ContextSnapshot fighting = Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build();
        harness.observe(fighting);
        assertTrue(harness.stabilizer.inCombat());

        ContextSnapshot quiet = Snapshots.plains();
        harness.hold(quiet, 7_000L);
        assertTrue(harness.stabilizer.inCombat());

        harness.hold(quiet, 1_000L);
        assertFalse(harness.stabilizer.inCombat());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_END));
    }
}
