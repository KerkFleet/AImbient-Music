package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.core.trigger.ToughMobRule;

/**
 * Evoker counting uses the 5 s damage-traded window. Fake clock.
 */
class EvokerEngagementWindowTest {

    @Test
    @DisplayName("An evoker is tough and one isolated exchange cannot stay engaged for 6 s")
    void isolatedEvokerExchangeCannotReachSixSeconds() {
        assertTrue(ToughMobRule.isTough("minecraft:evoker", 24.0f, 0.0f));

        AggroCounting counting = new AggroCounting();
        ClientCombatMemory memory = new ClientCombatMemory();
        AggroMobSample evoker = evokerSample();
        memory.observeDamageTraded(0L, 9, true);

        assertEquals(1, counting.evaluate(0L, List.of(evoker), memory, false, Set.of()).mobCount());
        assertEquals(1, counting.evaluate(5_000L, List.of(evoker), memory, false, Set.of()).mobCount());
        assertEquals(0, counting.evaluate(5_100L, List.of(evoker), memory, false, Set.of()).mobCount());
    }

    @Test
    @DisplayName("A further evoker exchange within 5 s keeps counting through 6 s")
    void furtherEvokerExchangeKeepsCountingThroughSixSeconds() {
        AggroCounting counting = new AggroCounting();
        ClientCombatMemory memory = new ClientCombatMemory();
        AggroMobSample evoker = evokerSample();
        memory.observeDamageTraded(0L, 9, true);
        memory.observeDamageTraded(4_000L, 9, true);

        assertEquals(1, counting.evaluate(6_000L, List.of(evoker), memory, false, Set.of()).mobCount());
    }

    private static AggroMobSample evokerSample() {
        return new AggroMobSample(
                9,
                "minecraft:evoker",
                true,
                true,
                false,
                false,
                false,
                false,
                false,
                false,
                -1,
                false,
                -1,
                true,
                false,
                false,
                true);
    }
}
