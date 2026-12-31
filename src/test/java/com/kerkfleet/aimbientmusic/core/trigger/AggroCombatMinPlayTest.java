package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;

/**
 * Fake-clock tests for the 15 s combat play floor after a 5 s quiet wait.
 */
class AggroCombatMinPlayTest {

    private static final long SEED = 41L;

    @Test
    @DisplayName("Combat music stays held at 14.9 s and fades once at 15 s")
    void shortFightHoldsFadeUntilFifteenSeconds() {
        DirectorHarness harness = playingAmbient();
        harness.observe(combatSnapshot(harness));
        assertEquals(PlaybackPriority.COMBAT, lastPriority(harness));

        harness.hold(combatSnapshot(harness), 5_000L);
        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.fades.isEmpty());

        long remaining = 14_900L - harness.director.combatPlayElapsedMillis();
        if (remaining > 0L) {
            harness.hold(Snapshots.plains(), remaining);
        }
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.fades.isEmpty());

        harness.hold(Snapshots.plains(), 100L);
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertEquals(1, harness.audio.fades.size());
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, harness.audio.fades.get(0).fadeMillis());

        harness.hold(Snapshots.plains(), DirectorSettings.DEFAULT_FADE_OUT_MILLIS);
        assertEquals(1, harness.audio.fades.size());
    }

    @Test
    @DisplayName("Combat that already played 15 s fades immediately after the quiet wait")
    void longFightFadesImmediatelyAfterQuietWait() {
        DirectorHarness harness = playingAmbient();
        harness.observe(combatSnapshot(harness));
        harness.hold(combatSnapshot(harness), 15_000L);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());

        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertEquals(1, harness.audio.fades.size());
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, harness.audio.fades.get(0).fadeMillis());
    }

    @Test
    @DisplayName("Default director settings use a 15 s combat play floor")
    void defaultSettingsUseFifteenSecondFloor() {
        assertEquals(15_000L, DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS);
        assertEquals(15_000L, DirectorSettings.defaults().combatMinPlayMillis());
    }

    private static DirectorHarness playingAmbient() {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS));
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }

    private static ContextSnapshot combatSnapshot(DirectorHarness harness) {
        return Snapshots.builder()
                .countingAggroMobs(1)
                .hostileNearby()
                .lastDamageTakenMillis(harness.clock.millis())
                .build();
    }

    private static PlaybackPriority lastPriority(DirectorHarness harness) {
        return harness.library.requests.get(harness.library.requests.size() - 1).priority();
    }
}
