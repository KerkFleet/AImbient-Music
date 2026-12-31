package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ClientCombatMemoryTest {

    @Test
    @DisplayName("Unset LocalPlayer hurt timestamps stay unknown until a client hit is seen")
    void unsetHurtTimestampsStayUnknown() {
        ClientCombatMemory memory = new ClientCombatMemory();

        memory.observePlayer(1_000L, 20.0f, false, 0, 0, 200);

        assertEquals(-1L, EntityTickTimes.millisSince(0, 200));
        assertEquals(-1L, memory.millisSinceDamageTaken(1_000L));
        assertEquals(-1L, memory.millisSinceDamageDealt(1_000L));
    }

    @Test
    @DisplayName("A health drop latches damage taken even when hurt timestamps stay unset")
    void healthDropLatchesDamageTaken() {
        ClientCombatMemory memory = new ClientCombatMemory();
        memory.observePlayer(1_000L, 20.0f, false, 0, 0, 200);

        memory.observePlayer(2_000L, 17.0f, false, 0, 0, 220);

        assertEquals(0L, memory.millisSinceDamageTaken(2_000L));
        assertEquals(500L, memory.millisSinceDamageTaken(2_500L));
    }

    @Test
    @DisplayName("A client last-damage source latches damage taken")
    void lastDamageSourceLatchesDamageTaken() {
        ClientCombatMemory memory = new ClientCombatMemory();
        memory.observePlayer(1_000L, 20.0f, false, 0, 0, 200);

        memory.observePlayer(1_500L, 20.0f, true, 0, 0, 210);

        assertEquals(0L, memory.millisSinceDamageTaken(1_500L));
    }

    @Test
    @DisplayName("A nearby hostile health drop latches damage dealt")
    void hostileHealthDropLatchesDamageDealt() {
        ClientCombatMemory memory = new ClientCombatMemory();
        var seen = ClientCombatMemory.newSeenIds();
        memory.observeHostile(1_000L, 7, 20.0f, seen);
        memory.retainHostiles(seen);

        seen = ClientCombatMemory.newSeenIds();
        memory.observeHostile(1_400L, 7, 14.0f, seen);
        memory.retainHostiles(seen);

        assertEquals(0L, memory.millisSinceDamageDealt(1_400L));
    }

    @Test
    @DisplayName("Healing does not invent a combat hit")
    void healingDoesNotLatchDamage() {
        ClientCombatMemory memory = new ClientCombatMemory();
        memory.observePlayer(1_000L, 17.0f, false, 0, 0, 200);

        memory.observePlayer(2_000L, 18.0f, false, 0, 0, 220);

        assertEquals(-1L, memory.millisSinceDamageTaken(2_000L));
    }

    @Test
    @DisplayName("Per-entity health drops record damage traded with that mob")
    void perEntityHealthDropRecordsDamageTraded() {
        ClientCombatMemory memory = new ClientCombatMemory();
        var seen = ClientCombatMemory.newSeenIds();
        memory.observeHostile(1_000L, 7, 20.0f, seen);
        memory.observeHostile(1_400L, 7, 14.0f, seen);

        assertEquals(0L, memory.millisSinceDamageTraded(7, 1_400L));
        assertEquals(-1L, memory.millisSinceHitPlayer(7, 1_400L));
        assertEquals(-1L, memory.millisSinceCombatDamage(1_400L));
    }

    @Test
    @DisplayName("Combat damage latch is independent of generic damage taken")
    void combatDamageLatchIsIndependentOfGenericDamage() {
        ClientCombatMemory memory = new ClientCombatMemory();
        memory.observePlayer(1_000L, 20.0f, false, 0, 0, 200);
        memory.observePlayer(2_000L, 17.0f, true, 0, 0, 220);

        assertEquals(0L, memory.millisSinceDamageTaken(2_000L));
        assertEquals(-1L, memory.millisSinceCombatDamage(2_000L));

        memory.observeCombatDamage(2_000L);
        assertEquals(0L, memory.millisSinceCombatDamage(2_000L));
    }

    @Test
    @DisplayName("A hit on the player records damage traded and the 3 s hit window")
    void hitOnPlayerRecordsHitWindow() {
        ClientCombatMemory memory = new ClientCombatMemory();
        memory.observeDamageTraded(2_000L, 9, true);

        assertEquals(0L, memory.millisSinceDamageTraded(9, 2_000L));
        assertEquals(500L, memory.millisSinceHitPlayer(9, 2_500L));
        assertEquals(0L, memory.millisSinceDamageTaken(2_000L));
    }

    @Test
    @DisplayName("Mob damage within 5 s sums toward the combat-music HP row")
    void mobDamageWithinFiveSecondsSumsTowardHpRow() {
        ClientCombatMemory memory = new ClientCombatMemory();
        memory.observePlayer(0L, 20.0f, false, 0, 0, 0, true);
        memory.observePlayer(1_000L, 17.0f, false, 0, 0, 20, true);
        memory.observePlayer(2_000L, 14.0f, false, 0, 0, 40, true);

        assertEquals(6.0f, memory.recentMobDamageHp(2_000L), 0.001f);
        assertEquals(6.0f, memory.recentMobDamageHp(6_000L), 0.001f);
        assertEquals(3.0f, memory.recentMobDamageHp(6_001L), 0.001f);
        assertEquals(0.0f, memory.recentMobDamageHp(7_001L), 0.001f);
    }

    @Test
    @DisplayName("Non-mob damage does not count toward the combat-music HP row")
    void nonMobDamageDoesNotCountTowardHpRow() {
        ClientCombatMemory memory = new ClientCombatMemory();
        memory.observePlayer(0L, 20.0f, false, 0, 0, 0, false);
        memory.observePlayer(1_000L, 12.0f, true, 0, 0, 20, false);

        assertEquals(0L, memory.millisSinceDamageTaken(1_000L));
        assertEquals(0.0f, memory.recentMobDamageHp(1_000L), 0.001f);
    }

    @Test
    @DisplayName("Reset clears the 5 s mob-damage HP window")
    void resetClearsMobDamageWindow() {
        ClientCombatMemory memory = new ClientCombatMemory();
        memory.observePlayer(0L, 20.0f, false, 0, 0, 0, true);
        memory.observePlayer(500L, 14.0f, false, 0, 0, 10, true);
        memory.reset();

        assertEquals(0.0f, memory.recentMobDamageHp(500L), 0.001f);
    }
}
