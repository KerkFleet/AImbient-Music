package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.kerkfleet.aimbientmusic.client.gather.AggroCounting;
import com.kerkfleet.aimbientmusic.client.gather.AggroCountingResult;
import com.kerkfleet.aimbientmusic.client.gather.AggroMobSample;
import com.kerkfleet.aimbientmusic.client.gather.ClientCombatMemory;
import com.kerkfleet.aimbientmusic.client.gather.CountingAggroMob;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;

/**
 * Combat music starts only when a threat row is met. Fake clocks and a fixed
 * seed. Default production intensity is Normal until the setting exists.
 */
class CombatThreatMusicTest {

    private static final long SEED = 41L;

    @Test
    @DisplayName("Default intensity is Normal")
    void defaultIntensityIsNormal() {
        assertEquals(CombatIntensity.NORMAL, CombatIntensity.DEFAULT);
        assertEquals(3, CombatIntensity.DEFAULT.countingMobThreshold());
        assertEquals(10_000L, CombatIntensity.DEFAULT.basicEngagementMillis());
        assertEquals(6.0f, CombatIntensity.DEFAULT.mobDamageHp());
    }

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("One tough mob stays ambient at 5.9 s and starts combat music at 6 s")
    void toughMobStartsAtSixSeconds(CombatIntensity intensity) {
        DirectorHarness harness = playingAmbient(intensity);
        ContextSnapshot fight = toughFight(1);

        harness.observe(fight);
        assertAmbient(harness);
        harness.hold(fight, 5_900L);
        assertAmbient(harness);
        harness.hold(fight, 100L);
        assertCombatMusic(harness);
    }

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("One basic mob stays ambient until the intensity engagement time")
    void basicMobStartsAtIntensityEngagement(CombatIntensity intensity) {
        DirectorHarness harness = playingAmbient(intensity);
        ContextSnapshot fight = basicFight(1);
        long limit = intensity.basicEngagementMillis();

        harness.observe(fight);
        assertAmbient(harness);
        harness.hold(fight, limit - 100L);
        assertAmbient(harness);
        harness.hold(fight, 100L);
        assertCombatMusic(harness);
    }

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("The counting-mob row starts combat music immediately")
    void countingMobRowStartsImmediately(CombatIntensity intensity) {
        DirectorHarness harness = playingAmbient(intensity);
        harness.observe(basicFight(intensity.countingMobThreshold()));
        assertCombatMusic(harness);
    }

    @Test
    @DisplayName("Normal: two basic mobs stay ambient until 10 s or 6 HP")
    void normalTwoBasicMobsStayAmbientUntilAnotherRow() {
        DirectorHarness harness = playingAmbient(CombatIntensity.NORMAL);
        ContextSnapshot fight = basicFight(2);

        harness.observe(fight);
        assertAmbient(harness);
        harness.hold(fight, 9_900L);
        assertAmbient(harness);

        DirectorHarness damaged = playingAmbient(CombatIntensity.NORMAL);
        damaged.observe(Snapshots.builder()
                .basicCountingMobs(2)
                .recentMobDamageHp(6.0f)
                .build());
        assertCombatMusic(damaged);
    }

    @Test
    @DisplayName("Low: three basic mobs stay ambient through 11.9 s and start music at 12 s")
    void lowThreeBasicMobsStayAmbientUntilAnotherRow() {
        DirectorHarness harness = playingAmbient(CombatIntensity.LOW);
        ContextSnapshot fight = basicFight(3);

        harness.observe(fight);
        assertAmbient(harness);
        harness.hold(fight, 11_900L);
        assertAmbient(harness);
        harness.hold(fight, 100L);
        assertCombatMusic(harness);

        DirectorHarness damaged = playingAmbient(CombatIntensity.LOW);
        damaged.observe(Snapshots.builder()
                .basicCountingMobs(3)
                .recentMobDamageHp(8.0f)
                .build());
        assertCombatMusic(damaged);
    }

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("A skeleton killed before the sustained time with no damage stays ambient")
    void skeletonKilledEarlyStaysAmbient(CombatIntensity intensity) {
        DirectorHarness harness = playingAmbient(intensity);
        ContextSnapshot fight = Snapshots.builder()
                .combatThreatMobs(CombatThreatMob.basic(7))
                .build();

        harness.observe(fight);
        harness.hold(fight, intensity.basicEngagementMillis() - 1_000L);
        harness.observe(Snapshots.plains());
        assertAmbient(harness);
        assertFalse(harness.director.currentPriority() == PlaybackPriority.COMBAT);
    }

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("HP boundaries start combat music only at the intensity damage row")
    void hpBoundaries(CombatIntensity intensity) {
        DirectorHarness below = playingAmbient(intensity);
        below.observe(Snapshots.builder()
                .basicCountingMobs(1)
                .recentMobDamageHp(intensity.mobDamageHp() - 0.1f)
                .build());
        assertAmbient(below);

        DirectorHarness at = playingAmbient(intensity);
        at.observe(Snapshots.builder()
                .basicCountingMobs(1)
                .recentMobDamageHp(intensity.mobDamageHp())
                .build());
        assertCombatMusic(at);
    }

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("A tough mob whose hits meet the HP row starts combat music before 6 s")
    void toughMobHpRowStartsBeforeSixSeconds(CombatIntensity intensity) {
        DirectorHarness harness = playingAmbient(intensity);
        harness.observe(Snapshots.builder()
                .toughCountingMob(4)
                .recentMobDamageHp(intensity.mobDamageHp())
                .build());
        assertCombatMusic(harness);
    }

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("A basic mob timer resets when it stops counting, then needs the full limit")
    void basicTimerResetsWhenMobStopsCounting(CombatIntensity intensity) {
        DirectorHarness harness = playingAmbient(intensity);
        ContextSnapshot counting = Snapshots.builder()
                .combatThreatMobs(CombatThreatMob.basic(11))
                .build();
        ContextSnapshot hidden = Snapshots.builder().noHostile().build();
        long limit = intensity.basicEngagementMillis();

        harness.observe(counting);
        harness.hold(counting, limit - 100L);
        assertAmbient(harness);
        harness.observe(hidden);
        harness.observe(counting);
        harness.hold(counting, limit - 100L);
        assertAmbient(harness);
        harness.hold(counting, 100L);
        assertCombatMusic(harness);
    }

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("A tough mob timer resets when it stops counting, then needs 6 s")
    void toughTimerResetsWhenMobStopsCounting(CombatIntensity intensity) {
        DirectorHarness harness = playingAmbient(intensity);
        ContextSnapshot counting = toughFight(12);
        ContextSnapshot hidden = Snapshots.builder().noHostile().build();

        harness.observe(counting);
        harness.hold(counting, 5_900L);
        assertAmbient(harness);
        harness.observe(hidden);
        harness.observe(counting);
        harness.hold(counting, 5_900L);
        assertAmbient(harness);
        harness.hold(counting, 100L);
        assertCombatMusic(harness);
    }

    @Test
    @DisplayName("A mob that loses line of sight but hit within 3 s keeps its timer")
    void recentHitKeepsTimerWithoutLineOfSight() {
        DirectorHarness harness = playingAmbient(CombatIntensity.NORMAL);
        AggroCounting counting = new AggroCounting();
        ClientCombatMemory memory = new ClientCombatMemory();

        observeLosFight(harness, counting, memory, true);
        holdLosFight(harness, counting, memory, 7_000L, true);
        memory.observeDamageTraded(harness.clock.millis(), 21, true);
        holdLosFight(harness, counting, memory, 2_000L, false);
        assertAmbient(harness);
        AggroCountingResult hidden = counting.evaluate(
                harness.clock.millis(),
                List.of(AggroMobSample.flagHostile(21, "minecraft:zombie", true, false)),
                memory,
                false,
                Set.of());
        assertEquals(1, hidden.mobCount());
        holdLosFight(harness, counting, memory, 1_000L, false);
        assertCombatMusic(harness);
    }

    @Test
    @DisplayName("Two basic mobs on Normal: first from 0 s starts music at 10 s")
    void twoBasicMobsFirstReachesTenSeconds() {
        DirectorHarness harness = playingAmbient(CombatIntensity.NORMAL);
        ContextSnapshot first = Snapshots.builder()
                .combatThreatMobs(CombatThreatMob.basic(1))
                .build();
        ContextSnapshot both = Snapshots.builder()
                .combatThreatMobs(CombatThreatMob.basic(1), CombatThreatMob.basic(2))
                .build();

        harness.observe(first);
        harness.hold(first, 4_000L);
        harness.observe(both);
        harness.hold(both, 5_900L);
        assertAmbient(harness);
        harness.hold(both, 100L);
        assertCombatMusic(harness);
    }

    @Test
    @DisplayName("Two basic mobs on Normal: first stops at 8 s, music waits for the second at 14 s")
    void twoBasicMobsSecondReachesOwnTenSeconds() {
        DirectorHarness harness = playingAmbient(CombatIntensity.NORMAL);
        ContextSnapshot first = Snapshots.builder()
                .combatThreatMobs(CombatThreatMob.basic(1))
                .build();
        ContextSnapshot both = Snapshots.builder()
                .combatThreatMobs(CombatThreatMob.basic(1), CombatThreatMob.basic(2))
                .build();
        ContextSnapshot second = Snapshots.builder()
                .combatThreatMobs(CombatThreatMob.basic(2))
                .build();

        harness.observe(first);
        harness.hold(first, 4_000L);
        harness.observe(both);
        harness.hold(both, 4_000L);
        harness.observe(second);
        harness.hold(second, 5_900L);
        assertAmbient(harness);
        harness.hold(second, 100L);
        assertCombatMusic(harness);
    }

    @Test
    @DisplayName("Below-threshold engaged aggro keeps ambient while combat state is active")
    void belowThresholdEngagedAggroKeepsAmbient() {
        StabilizerHarness stabilizer = new StabilizerHarness(SEED, CombatIntensity.NORMAL);
        stabilizer.observe(Snapshots.plains());
        ContextSnapshot fight = basicFight(1);
        stabilizer.observe(fight);
        stabilizer.hold(fight, 9_900L);

        assertTrue(stabilizer.stabilizer.inCombat());
        assertFalse(stabilizer.stabilizer.combatMusicReady());

        DirectorHarness harness = playingAmbient(CombatIntensity.NORMAL);
        harness.observe(fight);
        harness.hold(fight, 9_900L);
        assertAmbient(harness);
    }

    @Test
    @DisplayName("Once combat music starts it continues after the threat drops")
    void combatMusicContinuesAfterThreatDrops() {
        DirectorHarness harness = playingAmbient(CombatIntensity.NORMAL);
        harness.observe(basicFight(3));
        assertCombatMusic(harness);

        harness.hold(basicFight(1), 2_000L);
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
    }

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("A classified tough mob starts music at 6 s and a basic mob follows the basic time")
    void toughAndBasicFollowTheirOwnTimes(CombatIntensity intensity) {
        DirectorHarness tough = playingAmbient(intensity);
        ContextSnapshot toughFight = toughFight(31);
        tough.observe(toughFight);
        tough.hold(toughFight, 5_900L);
        assertAmbient(tough);
        tough.hold(toughFight, 100L);
        assertCombatMusic(tough);

        DirectorHarness basic = playingAmbient(intensity);
        ContextSnapshot oneBasic = Snapshots.builder()
                .combatThreatMobs(CombatThreatMob.basic(32))
                .build();
        long limit = intensity.basicEngagementMillis();
        basic.observe(oneBasic);
        basic.hold(oneBasic, limit - 100L);
        assertAmbient(basic);
        basic.hold(oneBasic, 100L);
        assertCombatMusic(basic);
    }

    @Test
    @DisplayName("An evoker that stops counting after one 5 s exchange stays ambient")
    void evokerIsolatedExchangeStaysAmbient() {
        DirectorHarness harness = playingAmbient(CombatIntensity.NORMAL);
        ContextSnapshot counting = toughFight(41);

        harness.observe(counting);
        harness.hold(counting, 5_000L);
        harness.observe(Snapshots.plains());
        assertAmbient(harness);
    }

    private static DirectorHarness playingAmbient(CombatIntensity intensity) {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS),
                intensity);
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        return harness;
    }

    private static ContextSnapshot basicFight(int count) {
        return Snapshots.builder().basicCountingMobs(count).build();
    }

    private static ContextSnapshot toughFight(int entityId) {
        return Snapshots.builder().toughCountingMob(entityId).build();
    }

    private static void observeLosFight(
            DirectorHarness harness,
            AggroCounting counting,
            ClientCombatMemory memory,
            boolean lineOfSight) {
        harness.observe(losSnapshot(harness, counting, memory, lineOfSight));
    }

    private static void holdLosFight(
            DirectorHarness harness,
            AggroCounting counting,
            ClientCombatMemory memory,
            long durationMillis,
            boolean lineOfSight) {
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            harness.clock.advance(step);
            observeLosFight(harness, counting, memory, lineOfSight);
            remaining -= step;
        }
    }

    private static ContextSnapshot losSnapshot(
            DirectorHarness harness,
            AggroCounting counting,
            ClientCombatMemory memory,
            boolean lineOfSight) {
        AggroCountingResult result = counting.evaluate(
                harness.clock.millis(),
                List.of(AggroMobSample.flagHostile(21, "minecraft:zombie", true, lineOfSight)),
                memory,
                false,
                Set.of());
        assertEquals(1, result.mobCount());
        CountingAggroMob mob = result.countingMobs().get(0);
        return Snapshots.builder()
                .combatThreatMobs(new CombatThreatMob(
                        mob.entityId(), mob.tough(), mob.countsTowardMobCount()))
                .build();
    }

    private static void assertAmbient(DirectorHarness harness) {
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
    }

    private static void assertCombatMusic(DirectorHarness harness) {
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
    }
}
