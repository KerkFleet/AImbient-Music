package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fake-clock tests for counting-aggro combat entry and exit.
 */
class ContextStabilizerCombatGateTest {

    @Test
    @DisplayName("After combat ends, combat damage without counting aggro does not restart combat")
    void combatDamageAfterCombatEndsDoesNotRestartCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        harness.observe(Snapshots.plains());
        harness.observe(Snapshots.builder().countingAggroMobs(1).hostileNearby().build());
        assertTrue(harness.stabilizer.inCombat());

        harness.hold(Snapshots.plains(), 5_000L);
        assertFalse(harness.stabilizer.inCombat());

        ContextSnapshot combatHit = Snapshots.builder()
                .nearbyHostilesWithoutAggro(1, 8.0)
                .lastDamageDealtMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
        harness.observe(combatHit);
        harness.hold(combatHit, 3_000L);

        assertFalse(harness.stabilizer.inCombat());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_START));
    }

    @Test
    @DisplayName("Combat damage without counting aggro does not enter combat")
    void combatDamageWithoutCountingAggroDoesNotEnterCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        harness.observe(Snapshots.plains());

        ContextSnapshot combatHit = Snapshots.builder()
                .nearbyHostilesWithoutAggro(1, 8.0)
                .lastDamageDealtMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
        harness.observe(combatHit);
        harness.hold(combatHit, 3_000L);

        assertFalse(harness.stabilizer.inCombat());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_START));
    }

    @Test
    @DisplayName("A stray hit without counting aggro does not enter combat")
    void strayHitWithoutAggroDoesNotEnterCombat() {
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
    @DisplayName("One counting aggro mob enters combat")
    void countingAggroEntersCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        harness.observe(Snapshots.plains());

        ContextSnapshot fighting = Snapshots.builder()
                .countingAggroMobs(1)
                .hostileNearby()
                .build();
        harness.observe(fighting);

        assertTrue(harness.stabilizer.inCombat());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_START));
    }

    @Test
    @DisplayName("Walled-in combat stays active at 4.9 s and ends at 5 s")
    void walledInEndsCombatAfterFiveSecondQuietWait() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        harness.observe(Snapshots.plains());
        harness.observe(Snapshots.builder().countingAggroMobs(1).hostileNearby().build());
        assertTrue(harness.stabilizer.inCombat());

        ContextSnapshot walledIn = Snapshots.builder()
                .nearbyHostilesWithoutAggro(1, 8.0)
                .build();
        harness.hold(walledIn, 4_900L);
        assertTrue(harness.stabilizer.inCombat());

        harness.hold(walledIn, 100L);
        assertFalse(harness.stabilizer.inCombat());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_END));
    }

    @Test
    @DisplayName("A hostile within 16 blocks without counting aggro does not start or hold combat")
    void sixteenBlockKeepAliveNoLongerStartsOrHoldsCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        ContextSnapshot nearby = Snapshots.builder()
                .nearbyHostilesWithoutAggro(1, 15.0)
                .build();

        harness.observe(Snapshots.plains());
        harness.observe(nearby);
        harness.hold(nearby, 6_000L);
        assertFalse(harness.stabilizer.inCombat());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_START));

        harness.observe(Snapshots.builder().countingAggroMobs(1).hostileNearby().build());
        assertTrue(harness.stabilizer.inCombat());

        harness.hold(nearby, 4_900L);
        assertTrue(harness.stabilizer.inCombat());
        harness.hold(nearby, 100L);
        assertFalse(harness.stabilizer.inCombat());
    }

    @Test
    @DisplayName("Two visible hostiles within 12 blocks no longer start combat")
    void twoVisibleHostilesNoLongerEnterCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        ContextSnapshot visible = Snapshots.builder()
                .nearbyHostilesWithoutAggro(2, 8.0)
                .visibleHostilesWithin12(2)
                .build();

        harness.observe(Snapshots.plains());
        harness.hold(visible, 7_000L);

        assertFalse(harness.stabilizer.inCombat());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_START));
    }

    @Test
    @DisplayName("A hostile behind a wall without counting aggro does not start combat")
    void hostileBehindWallDoesNotStartCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        ContextSnapshot behindWall = Snapshots.builder()
                .nearbyHostilesWithoutAggro(2, 14.0)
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
    @DisplayName("Spectator activity does not start combat from counting aggro")
    void spectatorDoesNotEnterCombat() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        ContextSnapshot spectator = Snapshots.builder()
                .activity("spectator")
                .countingAggroMobs(1)
                .hostileNearby()
                .build();

        harness.observe(Snapshots.plains());
        harness.hold(spectator, 2_000L);

        assertFalse(harness.stabilizer.inCombat());
    }

    @Test
    @DisplayName("Pause freezes the 5 s combat quiet wait")
    void pauseFreezesCombatQuietWait() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        harness.observe(Snapshots.plains());
        harness.observe(Snapshots.builder().countingAggroMobs(1).hostileNearby().build());
        assertTrue(harness.stabilizer.inCombat());

        ContextSnapshot pausedQuiet = Snapshots.builder().paused(true).build();
        harness.hold(pausedQuiet, 5_000L);
        assertTrue(harness.stabilizer.inCombat());

        harness.hold(Snapshots.plains(), 5_000L);
        assertFalse(harness.stabilizer.inCombat());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_END));
    }

    @Test
    @DisplayName("Recent combat damage keeps combat alive after counting aggro drops")
    void recentDamageHoldsCombatWithoutCountingAggro() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        harness.observe(Snapshots.plains());
        harness.observe(Snapshots.builder().countingAggroMobs(1).hostileNearby().build());
        assertTrue(harness.stabilizer.inCombat());

        ContextSnapshot recentHit = Snapshots.builder()
                .nearbyHostilesWithoutAggro(1, 8.0)
                .lastDamageTakenMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
        harness.observe(recentHit);
        harness.hold(recentHit, 3_000L);
        assertTrue(harness.stabilizer.inCombat());
    }

    @Test
    @DisplayName("Generic damage without combat damage does not hold combat")
    void genericDamageDoesNotHoldCombatWithoutCountingAggro() {
        StabilizerHarness harness = new StabilizerHarness(7L);
        harness.observe(Snapshots.plains());
        harness.observe(Snapshots.builder().countingAggroMobs(1).hostileNearby().build());
        assertTrue(harness.stabilizer.inCombat());

        ContextSnapshot fall = Snapshots.builder()
                .nearbyHostilesWithoutAggro(1, 8.0)
                .lastDamageTakenMillis(harness.clock.millis())
                .build();
        harness.hold(fall, 4_900L);
        assertTrue(harness.stabilizer.inCombat());
        harness.hold(fall, 100L);
        assertFalse(harness.stabilizer.inCombat());
    }

    @Test
    @DisplayName("Combat quiet wait is 5 s and boss quiet wait stays 8 s")
    void combatQuietIsFiveSecondsAndBossQuietStaysEight() {
        assertEquals(5_000L, ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        assertEquals(8_000L, ContextStabilizer.BOSS_EXIT_QUIET_MILLIS);
    }
}
