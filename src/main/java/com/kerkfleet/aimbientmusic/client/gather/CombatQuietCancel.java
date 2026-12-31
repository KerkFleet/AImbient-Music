package com.kerkfleet.aimbientmusic.client.gather;

/**
 * Decides whether a damage trade should cancel the combat quiet wait.
 */
public final class CombatQuietCancel {

    private CombatQuietCancel() {
    }

    /**
     * True when this mob hitting the player cancels the quiet wait.
     *
     * @param sample scanned or attributed mob
     * @return true for hostile or aggro attackers that are not fighting for the player
     */
    public static boolean hitPlayerCancels(AggroMobSample sample) {
        if (sample == null || !sample.alive() || sample.fightingForPlayer()) {
            return false;
        }
        return sample.enemy()
                || sample.neutral()
                || sample.aggressive()
                || aggroSignalActive(sample);
    }

    /**
     * True when the player hitting this mob cancels the quiet wait.
     *
     * @param sample scanned mob
     * @return true for hostile or aggro mobs and provoked neutrals
     */
    public static boolean playerHitCancels(AggroMobSample sample) {
        if (sample == null || !sample.alive() || sample.fightingForPlayer()) {
            return false;
        }
        if (unprovokedNeutral(sample)) {
            return false;
        }
        if (sample.aggressive() || aggroSignalActive(sample)) {
            return true;
        }
        if (sample.neutral()) {
            return false;
        }
        return sample.enemy();
    }

    private static boolean unprovokedNeutral(AggroMobSample sample) {
        if (sample.neutral() && !sample.aggressive()) {
            return true;
        }
        String entityTypeId = sample.entityTypeId();
        if ("minecraft:enderman".equals(entityTypeId)
                && !sample.endermanCreepy()
                && !sample.aggressive()) {
            return true;
        }
        return "minecraft:piglin".equals(entityTypeId) && !sample.aggressive();
    }

    private static boolean aggroSignalActive(AggroMobSample sample) {
        return sample.creeperSwelling()
                || sample.endermanCreepy()
                || sample.ghastCharging()
                || sample.blazeCharged()
                || sample.guardianBeamOnPlayer()
                || sample.vexCharging()
                || sample.shulkerPeek() == 100;
    }
}
