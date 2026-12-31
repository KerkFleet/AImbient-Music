package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;

/**
 * Mid-fight Combat Intensity changes apply at the next combat decision and
 * do not cut current combat music. Fake clock and a fixed seed.
 */
class CombatIntensityMidFightTest {

    private static final long SEED = 41L;

    @Test
    @DisplayName("Raising intensity mid-fight starts combat music at the next decision")
    void raisingIntensityStartsCombatMusicAtNextDecision() {
        DirectorHarness harness = playingAmbient(CombatIntensity.NORMAL);
        ContextSnapshot fight = Snapshots.builder().basicCountingMobs(2).build();

        harness.observe(fight);
        assertAmbient(harness);

        harness.director.applyCombatIntensity(CombatIntensity.HIGH);
        harness.observe(fight);

        assertEquals(CombatIntensity.HIGH, harness.director.combatIntensity());
        assertCombatMusic(harness);
    }

    @Test
    @DisplayName("Lowering intensity mid-fight does not cut current combat music")
    void loweringIntensityDoesNotCutCurrentCombatMusic() {
        DirectorHarness harness = playingAmbient(CombatIntensity.HIGH);
        ContextSnapshot fight = Snapshots.builder().basicCountingMobs(2).build();

        harness.observe(fight);
        assertCombatMusic(harness);
        String trackId = harness.audio.currentTrackId;

        harness.director.applyCombatIntensity(CombatIntensity.LOW);
        harness.hold(fight, 2_000L);

        assertEquals(CombatIntensity.LOW, harness.director.combatIntensity());
        assertCombatMusic(harness);
        assertEquals(trackId, harness.audio.currentTrackId);
        assertEquals(0, harness.generation.requests.size());
    }

    @Test
    @DisplayName("Intensity change during a below-threshold fight uses the new table")
    void intensityChangeDuringBelowThresholdFightUsesNewTable() {
        DirectorHarness harness = playingAmbient(CombatIntensity.LOW);
        ContextSnapshot fight = Snapshots.builder().basicCountingMobs(3).build();

        harness.observe(fight);
        harness.hold(fight, 4_000L);
        assertAmbient(harness);

        harness.director.applyCombatIntensity(CombatIntensity.NORMAL);
        harness.observe(fight);

        assertCombatMusic(harness);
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

    private static void assertAmbient(DirectorHarness harness) {
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
    }

    private static void assertCombatMusic(DirectorHarness harness) {
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
    }
}
