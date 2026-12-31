package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Cancel eligibility for quiet-wait re-engagement.
 */
class CombatQuietCancelTest {

    @Test
    @DisplayName("Hostile and aggro hits cancel the quiet wait")
    void hostileAndAggroHitsCancel() {
        assertTrue(CombatQuietCancel.hitPlayerCancels(
                AggroMobSample.flagHostile(1, "minecraft:zombie", true, true)));
        assertTrue(CombatQuietCancel.playerHitCancels(
                AggroMobSample.flagHostile(1, "minecraft:zombie", false, true)));
        assertTrue(CombatQuietCancel.playerHitCancels(
                provokedEnderman()));
        assertTrue(CombatQuietCancel.playerHitCancels(angryWolf()));
    }

    @Test
    @DisplayName("Passives, unprovoked neutrals, and player-side fighters do not cancel")
    void nonCancelMobsDoNotCancel() {
        assertFalse(CombatQuietCancel.playerHitCancels(cow()));
        assertFalse(CombatQuietCancel.playerHitCancels(unprovokedEnderman()));
        assertFalse(CombatQuietCancel.playerHitCancels(unprovokedPiglin()));
        assertFalse(CombatQuietCancel.playerHitCancels(unprovokedWolf()));
        assertFalse(CombatQuietCancel.hitPlayerCancels(tamedWolf()));
        assertFalse(CombatQuietCancel.playerHitCancels(tamedWolf()));
        assertFalse(CombatQuietCancel.hitPlayerCancels(ironGolem()));
        assertFalse(CombatQuietCancel.playerHitCancels(ironGolem()));
    }

    private static AggroMobSample provokedEnderman() {
        return new AggroMobSample(
                2, "minecraft:enderman", true, true, false,
                false, true, false, false, false, -1, false, -1,
                true, false, false);
    }

    private static AggroMobSample unprovokedEnderman() {
        return new AggroMobSample(
                3, "minecraft:enderman", true, true, false,
                false, false, false, false, false, -1, false, -1,
                true, false, false);
    }

    private static AggroMobSample unprovokedPiglin() {
        return AggroMobSample.flagHostile(4, "minecraft:piglin", false, true);
    }

    private static AggroMobSample angryWolf() {
        return new AggroMobSample(
                5, "minecraft:wolf", true, true, true,
                false, false, false, false, false, -1, false, -1,
                false, true, false);
    }

    private static AggroMobSample unprovokedWolf() {
        return new AggroMobSample(
                6, "minecraft:wolf", true, true, false,
                false, false, false, false, false, -1, false, -1,
                false, true, false);
    }

    private static AggroMobSample tamedWolf() {
        return new AggroMobSample(
                7, "minecraft:wolf", true, true, true,
                false, false, false, false, false, -1, false, -1,
                false, true, true);
    }

    private static AggroMobSample ironGolem() {
        return new AggroMobSample(
                9, "minecraft:iron_golem", true, true, true,
                false, false, false, false, false, -1, false, -1,
                false, true, true);
    }

    private static AggroMobSample cow() {
        return new AggroMobSample(
                8, "minecraft:cow", true, true, false,
                false, false, false, false, false, -1, false, -1,
                false, false, false);
    }
}
