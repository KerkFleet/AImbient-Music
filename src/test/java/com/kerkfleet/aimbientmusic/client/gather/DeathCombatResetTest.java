package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Death clears client combat memory, aggro holds, and split-slime tracking.
 */
class DeathCombatResetTest {

    @Test
    @DisplayName("Dead player health clears combat memory and aggro holds")
    void deadPlayerClearsCombatMemoryAndAggroHolds() {
        ClientCombatMemory memory = new ClientCombatMemory();
        AggroCounting counting = new AggroCounting();
        SplitSlimeTracker splits = new SplitSlimeTracker();
        memory.observePlayer(0L, 20.0f, false, 0, 0, 0, true);
        memory.observePlayer(500L, 14.0f, false, 0, 0, 10, true);
        memory.observeDamageTraded(500L, 3, true);
        counting.evaluate(
                500L,
                List.of(AggroMobSample.flagHostile(3, "minecraft:zombie", true, true)),
                memory,
                false,
                Set.of());

        assertTrue(DeathCombatReset.playerDead(0.0f, false));
        DeathCombatReset.resetIfDead(0.0f, false, memory, counting, splits);

        assertEquals(0.0f, memory.recentMobDamageHp(500L), 0.001f);
        assertEquals(-1L, memory.millisSinceDamageTaken(500L));
        assertEquals(-1L, memory.millisSinceHitPlayer(3, 500L));
        AggroCountingResult after = counting.evaluate(
                2_600L,
                List.of(AggroMobSample.flagHostile(3, "minecraft:zombie", false, true)),
                memory,
                false,
                Set.of());
        assertEquals(0, after.mobCount());
    }

    @Test
    @DisplayName("Living player keeps combat memory")
    void livingPlayerKeepsCombatMemory() {
        ClientCombatMemory memory = new ClientCombatMemory();
        memory.observePlayer(0L, 20.0f, false, 0, 0, 0, true);
        memory.observePlayer(500L, 14.0f, false, 0, 0, 10, true);

        assertFalse(DeathCombatReset.playerDead(20.0f, true));
        DeathCombatReset.resetIfDead(20.0f, true, memory, new AggroCounting(), new SplitSlimeTracker());

        assertEquals(6.0f, memory.recentMobDamageHp(500L), 0.001f);
    }

    @Test
    @DisplayName("Gatherer resets combat memory when the player is dead")
    void gathererResetsCombatMemoryWhenPlayerDead() throws Exception {
        String gatherer = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/MinecraftGameStateGatherer.java"));
        assertTrue(gatherer.contains("DeathCombatReset.resetIfDead"));
        assertTrue(gatherer.contains("player.getHealth()"));
        assertTrue(gatherer.contains("player.isAlive()"));
    }
}
