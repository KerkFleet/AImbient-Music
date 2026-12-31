package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.kerkfleet.aimbientmusic.client.gather.AggroCounting;
import com.kerkfleet.aimbientmusic.client.gather.ClientCombatMemory;
import com.kerkfleet.aimbientmusic.client.gather.DeathCombatReset;
import com.kerkfleet.aimbientmusic.client.gather.SplitSlimeTracker;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Death and respawn clear combat so leftover fight state cannot restart music.
 * Fake clocks and a fixed seed.
 */
class MusicDirectorDeathRespawnResetTest {

    private static final long SEED = 63L;

    @Test
    @DisplayName("Die during combat then respawn leaves inCombat false")
    void dieDuringCombatThenRespawnLeavesInCombatFalse() {
        StabilizerHarness stabilizer = new StabilizerHarness(SEED, CombatIntensity.NORMAL);
        stabilizer.observe(Snapshots.plains());
        ContextSnapshot fight = Snapshots.builder().combatMusic().recentMobDamageHp(6.0f).build();
        stabilizer.observe(fight);
        assertTrue(stabilizer.stabilizer.inCombat());
        assertTrue(stabilizer.stabilizer.combatMusicReady());

        stabilizer.observe(deadSnapshot(fight));
        assertFalse(stabilizer.stabilizer.inCombat());
        assertFalse(stabilizer.stabilizer.combatMusicReady());

        stabilizer.observe(Snapshots.plains());
        assertFalse(stabilizer.stabilizer.inCombat());
        assertFalse(stabilizer.stabilizer.combatMusicReady());

        DirectorHarness harness = playingCombat(new FakeGenerationPort());
        harness.observe(deadSnapshot(harness.current));
        harness.observe(Snapshots.plains());
        assertFalse(harness.director.inCombat());
        assertFalse(harness.director.combatMusicReady());
    }

    @Test
    @DisplayName("Die during combat then respawn starts no combat generation or combat track")
    void dieDuringCombatThenRespawnStartsNoCombatGenerationOrTrack() {
        FakeGenerationPort generation = new FakeGenerationPort();
        generation.availability = GenerationAvailability.AVAILABLE;
        DirectorHarness harness = playingCombat(generation);
        int generationBeforeDeath = combatGenerationCount(generation);
        int combatPlaysBeforeDeath = combatPlayCount(harness);

        harness.observe(deadSnapshot(harness.current));
        assertEquals(MusicDirectorState.IDLE, harness.director.state());
        assertFalse(harness.director.inCombat());

        harness.observe(Snapshots.plains());
        harness.hold(Snapshots.plains(), 2_000L);

        assertFalse(harness.director.inCombat());
        assertNotEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertEquals(combatPlaysBeforeDeath, combatPlayCount(harness));
        assertEquals(generationBeforeDeath, combatGenerationCount(generation));
        assertFalse(hasCombatPlayAfter(harness, combatPlaysBeforeDeath));
    }

    @Test
    @DisplayName("Death clears combat memory so leftover HP cannot start combat music")
    void deathClearsCombatMemory() {
        ClientCombatMemory memory = new ClientCombatMemory();
        AggroCounting counting = new AggroCounting();
        SplitSlimeTracker splits = new SplitSlimeTracker();
        memory.observePlayer(0L, 20.0f, false, 0, 0, 0, true);
        memory.observePlayer(1_000L, 14.0f, false, 0, 0, 20, true);
        memory.observeDamageTraded(1_000L, 7, true);
        assertEquals(6.0f, memory.recentMobDamageHp(1_000L), 0.001f);

        DeathCombatReset.resetIfDead(0.0f, false, memory, counting, splits);

        assertEquals(0.0f, memory.recentMobDamageHp(1_000L), 0.001f);
        assertEquals(-1L, memory.millisSinceDamageTaken(1_000L));
        assertEquals(-1L, memory.millisSinceDamageTraded(7, 1_000L));

        DirectorHarness harness = playingAmbient();
        harness.observe(Snapshots.builder()
                .basicCountingMobs(1)
                .recentMobDamageHp(memory.recentMobDamageHp(harness.clock.millis()))
                .build());
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        assertFalse(harness.director.combatMusicReady());
    }

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("A basic mob that re-engages after respawn starts its timer from zero")
    void basicMobReengageAfterRespawnStartsTimerFromZero(CombatIntensity intensity) {
        DirectorHarness harness = playingAmbient(intensity);
        ContextSnapshot fight = Snapshots.builder()
                .combatThreatMobs(CombatThreatMob.basic(11))
                .build();
        long limit = intensity.basicEngagementMillis();

        harness.observe(fight);
        harness.hold(fight, limit - 100L);
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());

        harness.observe(deadSnapshot(fight));
        assertFalse(harness.director.inCombat());
        harness.observe(fight);
        harness.hold(fight, limit - 100L);
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        assertFalse(harness.director.combatMusicReady());

        harness.hold(fight, 100L);
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertTrue(harness.director.combatMusicReady());
    }

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("A tough mob that re-engages after respawn starts its timer from zero")
    void toughMobReengageAfterRespawnStartsTimerFromZero(CombatIntensity intensity) {
        DirectorHarness harness = playingAmbient(intensity);
        ContextSnapshot fight = Snapshots.builder().toughCountingMob(12).build();

        harness.observe(fight);
        harness.hold(fight, 5_900L);
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());

        harness.observe(deadSnapshot(fight));
        assertFalse(harness.director.inCombat());
        harness.observe(fight);
        harness.hold(fight, 5_900L);
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        assertFalse(harness.director.combatMusicReady());

        harness.hold(fight, 100L);
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertTrue(harness.director.combatMusicReady());
    }

    @Test
    @DisplayName("Death during the quiet wait resets combat before respawn")
    void deathDuringQuietWaitResetsCombat() {
        StabilizerHarness stabilizer = new StabilizerHarness(SEED, CombatIntensity.NORMAL);
        stabilizer.observe(Snapshots.plains());
        ContextSnapshot fight = Snapshots.builder().combatMusic().build();
        stabilizer.observe(fight);
        assertTrue(stabilizer.stabilizer.inCombat());

        stabilizer.observe(Snapshots.plains());
        assertTrue(stabilizer.stabilizer.inCombat());

        stabilizer.observe(deadSnapshot(Snapshots.plains()));
        assertFalse(stabilizer.stabilizer.inCombat());

        stabilizer.observe(Snapshots.plains());
        assertFalse(stabilizer.stabilizer.inCombat());
    }

    @Test
    @DisplayName("Die during the min-play hold then respawn does not resume leftover combat")
    void dieDuringMinPlayHoldThenRespawnDoesNotResumeLeftoverCombat() {
        StabilizerHarness stabilizer = new StabilizerHarness(SEED, CombatIntensity.NORMAL);
        stabilizer.observe(Snapshots.plains());
        ContextSnapshot fight = Snapshots.builder().combatMusic().build();
        stabilizer.observe(fight);
        stabilizer.hold(fight, 5_000L);
        stabilizer.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        assertFalse(stabilizer.stabilizer.inCombat());
        stabilizer.stabilizer.setCombatHoldActive(true);

        stabilizer.observe(deadSnapshot(Snapshots.plains()));
        assertFalse(stabilizer.stabilizer.inCombat());
        assertFalse(stabilizer.stabilizer.combatMusicReady());

        ContextSnapshot leftoverCombatDamage = Snapshots.builder()
                .noHostile()
                .combatDamage(stabilizer.clock.millis())
                .build();
        stabilizer.observe(leftoverCombatDamage);
        assertFalse(stabilizer.stabilizer.inCombat());
        assertFalse(stabilizer.stabilizer.combatMusicReady());

        FakeGenerationPort generation = new FakeGenerationPort();
        generation.availability = GenerationAvailability.AVAILABLE;
        DirectorHarness harness = playingCombat(generation);
        harness.hold(countingAggro(), 5_000L);
        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertTrue(harness.audio.fades.isEmpty());
        assertFalse(harness.director.looping());
        assertFalse(harness.director.inCombat());
        assertTrue(harness.director.combatPlayElapsedMillis()
                < DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS);

        int generationBeforeDeath = combatGenerationCount(generation);
        int combatPlaysBeforeDeath = combatPlayCount(harness);

        harness.observe(deadSnapshot(harness.current));
        assertEquals(MusicDirectorState.IDLE, harness.director.state());
        assertFalse(harness.director.inCombat());

        ContextSnapshot respawnLeftoverDamage = Snapshots.builder()
                .noHostile()
                .combatDamage(harness.clock.millis())
                .build();
        harness.observe(respawnLeftoverDamage);
        harness.hold(respawnLeftoverDamage, 2_000L);

        assertFalse(harness.director.inCombat());
        assertFalse(harness.director.combatMusicReady());
        assertNotEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertEquals(combatPlaysBeforeDeath, combatPlayCount(harness));
        assertEquals(generationBeforeDeath, combatGenerationCount(generation));
        assertFalse(hasCombatPlayAfter(harness, combatPlaysBeforeDeath));
    }

    private static DirectorHarness playingCombat(FakeGenerationPort generation) {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS),
                generation,
                CombatIntensity.NORMAL);
        harness.finishWarmup();
        harness.completeEntryDelay();
        harness.observe(Snapshots.builder().combatMusic().build());
        harness.completeEntryDelay();
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.director.inCombat());
        return harness;
    }

    private static DirectorHarness playingAmbient() {
        return playingAmbient(CombatIntensity.NORMAL);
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

    private static ContextSnapshot deadSnapshot(ContextSnapshot living) {
        return Snapshots.builder()
                .sessionId(living.sessionId())
                .health(0.0f)
                .activity("dead")
                .combatThreatMobs(living.combatThreatMobs().toArray(CombatThreatMob[]::new))
                .recentMobDamageHp(living.recentMobDamageHp())
                .lastDamageTakenMillis(living.lastDamageTakenMillis())
                .combatDamage(living.lastCombatDamageMillis())
                .build();
    }

    private static ContextSnapshot countingAggro() {
        return Snapshots.builder().countingAggroMobs(1).hostileNearby().build();
    }

    private static int combatGenerationCount(FakeGenerationPort generation) {
        int count = 0;
        for (TrackRequest request : generation.requests) {
            if (request.priority() == PlaybackPriority.COMBAT) {
                count++;
            }
        }
        return count;
    }

    private static int combatPlayCount(DirectorHarness harness) {
        int count = 0;
        for (TrackRequest request : harness.library.requests) {
            if (request.priority() == PlaybackPriority.COMBAT) {
                count++;
            }
        }
        return count;
    }

    private static boolean hasCombatPlayAfter(DirectorHarness harness, int combatRequestsBefore) {
        int seen = 0;
        for (TrackRequest request : harness.library.requests) {
            if (request.priority() != PlaybackPriority.COMBAT) {
                continue;
            }
            seen++;
            if (seen > combatRequestsBefore) {
                return true;
            }
        }
        return false;
    }
}
