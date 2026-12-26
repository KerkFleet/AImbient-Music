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
    @DisplayName("Damage dealt plus a hostile within 16 blocks enters combat")
    void damageDealtAndHostileWithinSixteenEntersCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        harness.observe(Snapshots.plains());

        ContextSnapshot fighting = Snapshots.builder()
                .lastDamageDealtMillis(harness.clock.millis())
                .nearbyHostiles(1, 15.0)
                .build();
        harness.observe(fighting);

        assertTrue(harness.stabilizer.inCombat());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_START));
    }

    @Test
    @DisplayName("Two visible hostiles within 12 blocks for 6 s enter combat")
    void twoVisibleHostilesForSixSecondsEnterCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        ContextSnapshot visible = Snapshots.builder()
                .nearbyHostiles(2, 8.0)
                .visibleHostilesWithin12(2)
                .build();

        harness.observe(Snapshots.plains());
        harness.hold(visible, 5_000L);
        assertFalse(harness.stabilizer.inCombat());

        harness.hold(visible, 1_000L);
        assertTrue(harness.stabilizer.inCombat());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_START));
    }

    @Test
    @DisplayName("A hostile behind a solid block within 12-16 blocks for over 6 s does not start combat")
    void hostileBehindWallDoesNotStartCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        ContextSnapshot behindWall = Snapshots.builder()
                .nearbyHostiles(2, 14.0)
                .visibleHostilesWithin12(0)
                .build();

        harness.observe(Snapshots.plains());
        harness.hold(behindWall, 7_000L);

        assertFalse(harness.stabilizer.inCombat());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_START));
    }

    @Test
    @DisplayName("Passive animals never start combat")
    void passiveAnimalsNeverStartCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        ContextSnapshot passives = Snapshots.builder().noHostile().build();

        harness.observe(Snapshots.plains());
        harness.hold(passives, 7_000L);

        assertFalse(harness.stabilizer.inCombat());
    }

    @Test
    @DisplayName("One visible non-damaging hostile does not start proximity combat")
    void oneVisibleHostileDoesNotStartProximityCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        ContextSnapshot oneVisible = Snapshots.builder()
                .nearbyHostiles(1, 8.0)
                .visibleHostilesWithin12(1)
                .build();

        harness.observe(Snapshots.plains());
        harness.hold(oneVisible, 7_000L);

        assertFalse(harness.stabilizer.inCombat());
    }

    @Test
    @DisplayName("Visible hostiles beyond 12 blocks do not start proximity combat")
    void hostilesBeyondTwelveBlocksDoNotStartProximityCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        ContextSnapshot far = Snapshots.builder()
                .nearbyHostiles(2, 13.0)
                .visibleHostilesWithin12(0)
                .build();

        harness.observe(Snapshots.plains());
        harness.hold(far, 7_000L);

        assertFalse(harness.stabilizer.inCombat());
    }

    @Test
    @DisplayName("Pause freezes the 6 s visible-hostile dwell")
    void pauseFreezesVisibleHostileDwell() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        ContextSnapshot visible = Snapshots.builder()
                .nearbyHostiles(2, 8.0)
                .visibleHostilesWithin12(2)
                .build();
        ContextSnapshot pausedVisible = Snapshots.builder()
                .nearbyHostiles(2, 8.0)
                .visibleHostilesWithin12(2)
                .paused(true)
                .build();

        harness.observe(Snapshots.plains());
        harness.hold(visible, 3_000L);
        harness.hold(pausedVisible, 6_000L);
        assertFalse(harness.stabilizer.inCombat());

        harness.hold(visible, 3_000L);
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
