package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fake-snapshot counting rules with a fake clock. Combat state is unchanged.
 */
class AggroCountingTest {

    private static final long SEED = 13L;

    @Test
    @DisplayName("Aggressive mob with line of sight counts")
    void aggressiveMobWithLineOfSightCounts() {
        Fixture fixture = new Fixture();
        AggroCountingResult result = fixture.count(
                0L, AggroMobSample.flagHostile(1, "minecraft:zombie", true, true));

        assertEquals(1, result.mobCount());
        assertEquals(SEED, 13L);
    }

    @Test
    @DisplayName("Aggressive mob behind a wall with no recent hit does not count")
    void aggressiveMobBehindWallWithoutHitDoesNotCount() {
        Fixture fixture = new Fixture();
        AggroCountingResult result = fixture.count(
                0L, AggroMobSample.flagHostile(1, "minecraft:zombie", true, false));

        assertEquals(0, result.mobCount());
    }

    @Test
    @DisplayName("Aggressive mob behind a wall counts after a hit 2 s ago and not at 4 s")
    void wallHitWindowCountsAtTwoSecondsAndExpiresAtFour() {
        Fixture fixture = new Fixture();
        fixture.memory.observeDamageTraded(0L, 1, true);
        AggroMobSample hidden = AggroMobSample.flagHostile(1, "minecraft:skeleton", true, false);

        assertEquals(1, fixture.count(2_000L, hidden).mobCount());
        assertEquals(0, fixture.count(4_000L, hidden).mobCount());
    }

    @Test
    @DisplayName("Swelling creeper and provoked enderman count under the engagement rule")
    void swellingCreeperAndProvokedEndermanCount() {
        Fixture fixture = new Fixture();
        AggroMobSample creeper = sample(
                2, "minecraft:creeper", true, true, false, true, false);
        AggroMobSample enderman = sample(
                3, "minecraft:enderman", true, true, false, false, true);

        assertEquals(1, fixture.count(0L, creeper).mobCount());
        assertEquals(1, fixture.count(0L, enderman).mobCount());
        AggroMobSample hiddenCreeper = sample(
                2, "minecraft:creeper", true, false, false, true, false);
        assertEquals(0, fixture.count(0L, hiddenCreeper).mobCount());
    }

    @Test
    @DisplayName("Non-aggro hostile within 5 blocks never counts after the hold expires")
    void nonAggroHostileNeverCountsAfterHold() {
        Fixture fixture = new Fixture();
        fixture.count(0L, AggroMobSample.flagHostile(1, "minecraft:zombie", true, true));
        AggroCountingResult later = fixture.count(
                2_001L, AggroMobSample.flagHostile(1, "minecraft:zombie", false, true));

        assertEquals(0, later.mobCount());
    }

    @Test
    @DisplayName("Damage-traded fallback counts only inside 5 s, 12 s for phantoms")
    void damageTradedFallbackUsesFiveAndTwelveSecondWindows() {
        Fixture fixture = new Fixture();
        AggroMobSample slime = damageMob(4, "minecraft:slime");
        AggroMobSample phantom = damageMob(5, "minecraft:phantom");
        AggroMobSample modded = damageMob(6, "examplemod:brute");

        assertEquals(0, fixture.count(0L, slime).mobCount());
        fixture.memory.observeDamageTraded(0L, 4, true);
        fixture.memory.observeDamageTraded(0L, 5, false);
        fixture.memory.observeDamageTraded(0L, 6, true);
        assertEquals(1, fixture.count(5_000L, slime).mobCount());
        assertEquals(0, fixture.count(5_001L, slime).mobCount());
        assertEquals(1, fixture.count(11_000L, phantom).mobCount());
        fixture.memory.observeDamageTraded(11_000L, 5, true);
        assertEquals(1, fixture.count(22_000L, phantom).mobCount());
        assertEquals(0, fixture.count(23_001L, phantom).mobCount());
        assertEquals(1, fixture.count(1_000L, modded).mobCount());
        assertEquals(0, fixture.count(6_000L, modded).mobCount());
    }

    @Test
    @DisplayName("Zombie-family flag flicker keeps the engagement timer through the 2.0 s hold")
    void zombieFamilyFlickerKeepsHoldAndTimer() {
        Fixture fixture = new Fixture();
        String[] family = {
            "minecraft:zombie",
            "minecraft:husk",
            "minecraft:zombie_villager",
            "minecraft:zombified_piglin",
            "minecraft:drowned"
        };
        for (int i = 0; i < family.length; i++) {
            int id = 10 + i;
            fixture.counting.reset();
            fixture.count(0L, AggroMobSample.flagHostile(id, family[i], true, true));
            AggroCountingResult flicker = fixture.count(
                    1_000L, AggroMobSample.flagHostile(id, family[i], false, true));
            assertEquals(1, flicker.mobCount());
            assertEquals(1_000L, flicker.countingMobs().get(0).engagementMillis());
            fixture.count(2_000L, AggroMobSample.flagHostile(id, family[i], true, true));
            AggroCountingResult held = fixture.count(
                    3_900L, AggroMobSample.flagHostile(id, family[i], false, true));
            assertEquals(1, held.mobCount());
            assertEquals(3_900L, held.countingMobs().get(0).engagementMillis());
            AggroCountingResult expired = fixture.count(
                    4_001L, AggroMobSample.flagHostile(id, family[i], false, true));
            assertEquals(0, expired.mobCount());
        }
    }

    @Test
    @DisplayName("Hold still requires line of sight or a hit within 3 s")
    void holdStopsCountingWhenHiddenWithoutRecentHit() {
        Fixture fixture = new Fixture();
        fixture.count(0L, AggroMobSample.flagHostile(1, "minecraft:zombie", true, true));
        AggroCountingResult hidden = fixture.count(
                1_000L, AggroMobSample.flagHostile(1, "minecraft:zombie", false, false));

        assertEquals(0, hidden.mobCount());
    }

    @Test
    @DisplayName("Dead mob stops counting immediately")
    void deadMobStopsCountingImmediately() {
        Fixture fixture = new Fixture();
        fixture.count(0L, AggroMobSample.flagHostile(1, "minecraft:zombie", true, true));
        AggroMobSample dead = new AggroMobSample(
                1, "minecraft:zombie", false, true, true, false, false, false, false,
                false, -1, false, -1, true, false, false);

        assertEquals(0, fixture.count(100L, dead).mobCount());
    }

    @Test
    @DisplayName("Vanilla table holds and damage windows match the built-in signals")
    void vanillaTableHoldsAndDamageWindows() {
        Fixture fixture = new Fixture();
        assertEquals(1, fixture.count(0L, table(20, "minecraft:ghast", true, false, false, false, -1, false))
                .mobCount());
        assertEquals(1, fixture.count(3_000L, table(20, "minecraft:ghast", false, false, false, false, -1, false))
                .mobCount());
        assertEquals(0, fixture.count(3_001L, table(20, "minecraft:ghast", false, false, false, false, -1, false))
                .mobCount());

        fixture.counting.reset();
        assertEquals(1, fixture.count(0L, table(21, "minecraft:blaze", false, true, false, false, -1, false))
                .mobCount());
        assertEquals(1, fixture.count(6_000L, table(21, "minecraft:blaze", false, false, false, false, -1, false))
                .mobCount());
        assertEquals(0, fixture.count(6_001L, table(21, "minecraft:blaze", false, false, false, false, -1, false))
                .mobCount());

        fixture.counting.reset();
        assertEquals(1, fixture.count(0L, table(22, "minecraft:guardian", false, false, true, false, -1, false))
                .mobCount());
        assertEquals(1, fixture.count(3_000L, table(22, "minecraft:guardian", false, false, false, false, -1, false))
                .mobCount());
        fixture.counting.reset();
        assertEquals(1, fixture.count(0L, table(23, "minecraft:elder_guardian", false, false, true, false, -1, false))
                .mobCount());
        assertEquals(1, fixture.count(
                3_000L,
                table(23, "minecraft:elder_guardian", false, false, false, false, -1, false))
                .mobCount());
        fixture.counting.reset();
        assertEquals(0, fixture.count(0L, table(24, "minecraft:guardian", false, false, false, false, -1, false))
                .mobCount());

        fixture.counting.reset();
        assertEquals(1, fixture.count(0L, table(25, "minecraft:vex", false, false, false, true, -1, false))
                .mobCount());
        assertEquals(1, fixture.count(3_000L, table(25, "minecraft:vex", false, false, false, false, -1, false))
                .mobCount());

        fixture.counting.reset();
        assertEquals(1, fixture.count(0L, table(26, "minecraft:shulker", false, false, false, false, 100, false))
                .mobCount());
        assertEquals(0, fixture.count(0L, table(27, "minecraft:shulker", false, false, false, false, 30, false))
                .mobCount());
        assertEquals(0, fixture.count(0L, table(28, "minecraft:shulker", false, false, false, false, 0, false))
                .mobCount());

        fixture.counting.reset();
        assertEquals(0, fixture.count(0L, damageMob(29, "minecraft:witch")).mobCount());
        fixture.memory.observeDamageTraded(0L, 29, true);
        assertEquals(1, fixture.count(1_000L, damageMob(29, "minecraft:witch")).mobCount());
        fixture.counting.reset();
        assertEquals(1, fixture.count(0L, AggroMobSample.flagHostile(30, "minecraft:pillager", true, true))
                .mobCount());
        fixture.counting.reset();
        assertEquals(0, fixture.count(0L, damageMob(31, "minecraft:pillager")).mobCount());
        fixture.memory.observeDamageTraded(0L, 31, true);
        assertEquals(1, fixture.count(500L, damageMob(31, "minecraft:pillager")).mobCount());
    }

    @Test
    @DisplayName("Ghast fireball from outside the scan still counts")
    void ghastFireballFromOutsideScanCounts() {
        Fixture fixture = new Fixture();
        fixture.memory.observeDamageTraded(0L, 40, true);
        AggroCountingResult result = fixture.count(1_000L, ClientAggroReader.outsideGhast(40));

        assertEquals(1, result.mobCount());
        assertFalse(ClientNearbyMobScan.fallbackSamples(40.0, 32.0));
    }

    @Test
    @DisplayName("Neutrals are included but count only after damage")
    void neutralsCountOnlyAfterDamage() {
        Fixture fixture = new Fixture();
        String[] neutrals = {
            "minecraft:wolf",
            "minecraft:bee",
            "minecraft:polar_bear",
            "minecraft:iron_golem",
            "minecraft:panda"
        };
        for (int i = 0; i < neutrals.length; i++) {
            int id = 50 + i;
            AggroMobSample angry = neutral(id, neutrals[i], true, false);
            assertTrue(NeutralMobTable.isNeutral(neutrals[i]));
            assertEquals(0, fixture.count(0L, angry).mobCount());
            fixture.memory.observeDamageTraded(0L, id, true);
            assertEquals(1, fixture.count(1_000L, angry).mobCount());
            assertEquals(0, fixture.count(5_001L, angry).mobCount());
        }
        AggroMobSample tamed = neutral(60, "minecraft:wolf", true, true);
        fixture.memory.observeDamageTraded(0L, 60, true);
        assertEquals(0, fixture.count(100L, tamed).mobCount());
        AggroMobSample golem = neutral(61, "minecraft:iron_golem", true, true);
        fixture.memory.observeDamageTraded(0L, 61, true);
        assertEquals(0, fixture.count(100L, golem).mobCount());
    }

    @Test
    @DisplayName("Split children stay off the mob-count until they trade damage")
    void splitChildrenStayOffMobCountUntilDamage() {
        Fixture fixture = new Fixture();
        AggroMobSample parent = slime(70, "minecraft:slime", 4);
        fixture.splits.observe(List.of(parent), fixture.memory, 0L);
        List<AggroMobSample> children = List.of(
                slime(71, "minecraft:slime", 2),
                slime(72, "minecraft:slime", 2),
                slime(73, "minecraft:slime", 2),
                slime(74, "minecraft:slime", 2));
        fixture.memory.observeDamageTraded(1_000L, 71, true);
        fixture.memory.observeDamageTraded(1_000L, 72, true);
        fixture.memory.observeDamageTraded(1_000L, 73, true);
        fixture.memory.observeDamageTraded(1_000L, 74, true);
        Set<Integer> waiting = fixture.splits.observe(children, fixture.memory, 1_000L);
        AggroCountingResult afterDamage = fixture.counting.evaluate(
                1_000L, children, fixture.memory, false, waiting);
        assertEquals(4, afterDamage.mobCount());

        fixture.splits.reset();
        fixture.counting.reset();
        fixture.memory.reset();
        fixture.splits.observe(List.of(parent), fixture.memory, 0L);
        Set<Integer> stillWaiting = fixture.splits.observe(children, fixture.memory, 1_000L);
        AggroCountingResult beforeDamage = fixture.counting.evaluate(
                1_000L, children, fixture.memory, false, stillWaiting);
        assertEquals(0, beforeDamage.mobCount());
        assertEquals(4, stillWaiting.size());

        fixture.memory.observeDamageTraded(2_000L, 71, true);
        Set<Integer> oneHit = fixture.splits.observe(children, fixture.memory, 2_000L);
        AggroCountingResult oneCounting = fixture.counting.evaluate(
                2_000L, children, fixture.memory, false, oneHit);
        assertEquals(1, oneCounting.mobCount());

        fixture.splits.reset();
        fixture.counting.reset();
        fixture.memory.reset();
        AggroMobSample natural = slime(80, "minecraft:magma_cube", 2);
        fixture.memory.observeDamageTraded(0L, 80, true);
        Set<Integer> none = fixture.splits.observe(List.of(natural), fixture.memory, 0L);
        assertTrue(none.isEmpty());
        assertEquals(1, fixture.counting.evaluate(
                0L, List.of(natural), fixture.memory, false, none).mobCount());
    }

    @Test
    @DisplayName("Creative, spectator, and peaceful never accumulate timers")
    void suppressedModesNeverAccumulateTimers() {
        Fixture fixture = new Fixture();
        AggroMobSample zombie = AggroMobSample.flagHostile(1, "minecraft:zombie", true, true);
        fixture.count(0L, zombie);
        AggroCountingResult suppressed = fixture.counting.evaluate(
                5_000L, List.of(zombie), fixture.memory, true, Set.of());
        assertEquals(0, suppressed.mobCount());
        assertTrue(suppressed.timersSuppressed());
        AggroCountingResult resumed = fixture.count(6_000L, zombie);
        assertEquals(1, resumed.mobCount());
        assertEquals(0L, resumed.countingMobs().get(0).engagementMillis());
    }

    @Test
    @DisplayName("Fallback ignores entities outside max(32, boss radius)")
    void fallbackIgnoresEntitiesOutsideSearchRadius() {
        double radius = ClientNearbyMobScan.searchRadius(32.0);
        assertEquals(32.0, radius);
        assertTrue(ClientNearbyMobScan.fallbackSamples(32.0, radius));
        assertFalse(ClientNearbyMobScan.fallbackSamples(32.1, radius));
        assertEquals(48.0, ClientNearbyMobScan.searchRadius(48.0));
        assertFalse(ClientNearbyMobScan.fallbackSamples(49.0, 48.0));
    }

    private static AggroMobSample sample(
            int id,
            String type,
            boolean alive,
            boolean los,
            boolean aggressive,
            boolean swelling,
            boolean creepy) {
        return new AggroMobSample(
                id, type, alive, los, aggressive, swelling, creepy, false, false, false,
                -1, false, -1, true, false, false);
    }

    private static AggroMobSample damageMob(int id, String type) {
        boolean enemy = !NeutralMobTable.isNeutral(type);
        return new AggroMobSample(
                id, type, true, true, false, false, false, false, false, false,
                -1, false, type.contains("slime") ? 2 : -1, enemy, false, false);
    }

    private static AggroMobSample table(
            int id,
            String type,
            boolean ghast,
            boolean blaze,
            boolean beam,
            boolean vex,
            int peek,
            boolean aggressive) {
        return new AggroMobSample(
                id, type, true, true, aggressive, false, false, ghast, blaze, beam,
                peek, vex, -1, true, false, false);
    }

    private static AggroMobSample neutral(int id, String type, boolean aggressive, boolean ally) {
        return new AggroMobSample(
                id, type, true, true, aggressive, false, false, false, false, false,
                -1, false, -1, false, true, ally);
    }

    private static AggroMobSample slime(int id, String type, int size) {
        return new AggroMobSample(
                id, type, true, true, false, false, false, false, false, false,
                -1, false, size, true, false, false);
    }

    private static final class Fixture {
        private final AggroCounting counting = new AggroCounting();
        private final ClientCombatMemory memory = new ClientCombatMemory();
        private final SplitSlimeTracker splits = new SplitSlimeTracker();

        private AggroCountingResult count(long now, AggroMobSample sample) {
            return counting.evaluate(now, List.of(sample), memory, false, Set.of());
        }
    }
}
