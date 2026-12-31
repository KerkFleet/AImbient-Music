package com.kerkfleet.aimbientmusic.client.gather;

/**
 * Clears client combat memory when the local player is dead.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class DeathCombatReset {

    private DeathCombatReset() {
    }

    /**
     * True when health is gone or the player is no longer alive.
     *
     * @param health current player health
     * @param alive  {@code LocalPlayer.isAlive()}
     * @return true when combat memory must be cleared
     */
    public static boolean playerDead(float health, boolean alive) {
        return health <= 0.0f || !alive;
    }

    /**
     * Clears combat memory, aggro holds, and split tracking when the player is dead.
     *
     * @param health   current player health
     * @param alive    {@code LocalPlayer.isAlive()}
     * @param memory   combat damage memory
     * @param counting aggro counting holds
     * @param splits   split-slime tracker
     */
    public static void resetIfDead(
            float health,
            boolean alive,
            ClientCombatMemory memory,
            AggroCounting counting,
            SplitSlimeTracker splits) {
        if (!playerDead(health, alive)) {
            return;
        }
        if (memory != null) {
            memory.reset();
        }
        if (counting != null) {
            counting.reset();
        }
        if (splits != null) {
            splits.reset();
        }
    }
}
