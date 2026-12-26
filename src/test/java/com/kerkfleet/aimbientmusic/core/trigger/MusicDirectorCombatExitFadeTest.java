package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Combat and boss endings fade the looping track out and stay quiet.
 * Uses a fake clock and a fixed seed.
 */
class MusicDirectorCombatExitFadeTest {

    private static final long COMBAT_SEED = 32L;
    private static final long BOSS_SEED = 33L;

    @Test
    @DisplayName("Combat end fades combat music out and does not play combat afterwards")
    void combatEndFadesOutAndStaysQuiet() {
        DirectorHarness harness = playingAmbient(COMBAT_SEED);
        harness.observe(combatSnapshot(harness));
        assertCombatLanePlaying(harness, PlaybackPriority.COMBAT);
        int plays = harness.audio.plays.size();
        int requests = harness.library.requests.size();

        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        holdCombatFloor(harness);

        assertFadedToCooldown(harness, plays, requests);
        harness.hold(Snapshots.plains(), DirectorSettings.DEFAULT_FADE_OUT_MILLIS);
        assertFadedToCooldown(harness, plays, requests);
        assertEquals(1L, laneRequests(harness, PlaybackPriority.COMBAT));
    }

    @Test
    @DisplayName("Boss end fades boss music out and does not play boss afterwards")
    void bossEndFadesOutAndStaysQuiet() {
        DirectorHarness harness = playingAmbient(BOSS_SEED);
        ContextSnapshot boss = Snapshots.builder().bossBarVisible(true).build();
        harness.observe(boss);
        harness.hold(boss, ContextStabilizer.BOSS_HOLD_MILLIS);
        assertCombatLanePlaying(harness, PlaybackPriority.BOSS);
        int plays = harness.audio.plays.size();
        int requests = harness.library.requests.size();

        harness.hold(Snapshots.plains(), ContextStabilizer.BOSS_EXIT_QUIET_MILLIS);

        assertFadedToCooldown(harness, plays, requests);
        harness.hold(Snapshots.plains(), DirectorSettings.DEFAULT_FADE_OUT_MILLIS);
        assertFadedToCooldown(harness, plays, requests);
        assertEquals(1L, laneRequests(harness, PlaybackPriority.BOSS));
        assertEquals(0L, laneRequests(harness, PlaybackPriority.COMBAT));
    }

    @Test
    @DisplayName("Combat-end fade uses the configured fade-out duration")
    void combatEndFadeUsesConfiguredDuration() {
        DirectorHarness harness = new DirectorHarness(
                COMBAT_SEED,
                DirectorSettings.defaults()
                        .withMusicFrequency(MusicFrequency.BALANCED)
                        .withFadeOutMillis(9_000L));
        harness.finishWarmup();
        harness.completeEntryDelay();
        harness.observe(combatSnapshot(harness));
        assertCombatLanePlaying(harness, PlaybackPriority.COMBAT);

        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        holdCombatFloor(harness);

        assertEquals(1, harness.audio.fades.size());
        assertEquals(9_000L, harness.audio.fades.get(0).fadeMillis());
        assertEquals(FadeReason.TRACK_END, harness.audio.fades.get(0).reason());
    }

    private static void assertCombatLanePlaying(DirectorHarness harness, PlaybackPriority priority) {
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.director.looping());
        assertTrue(harness.audio.looping);
        assertEquals(priority, lastRequest(harness).priority());
    }

    private static void assertFadedToCooldown(DirectorHarness harness, int plays, int requests) {
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertFalse(harness.director.looping());
        assertFalse(harness.audio.looping);
        assertEquals(1, harness.audio.fades.size());
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, harness.audio.fades.get(0).fadeMillis());
        assertEquals(FadeReason.TRACK_END, harness.audio.fades.get(0).reason());
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(requests, harness.library.requests.size());
        assertEquals(null, harness.audio.currentTrackId);
    }

    private static long laneRequests(DirectorHarness harness, PlaybackPriority priority) {
        return harness.library.requests.stream()
                .filter(request -> request.priority() == priority)
                .count();
    }

    private static DirectorHarness playingAmbient(long seed) {
        DirectorHarness harness = new DirectorHarness(
                seed,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.BALANCED));
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }

    private static ContextSnapshot combatSnapshot(DirectorHarness harness) {
        return Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build();
    }

    private static TrackRequest lastRequest(DirectorHarness harness) {
        return harness.library.requests.get(harness.library.requests.size() - 1);
    }

    private static void holdCombatFloor(DirectorHarness harness) {
        if (harness.director.state() != MusicDirectorState.PLAYING) {
            return;
        }
        long remaining = DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS
                - harness.director.combatPlayElapsedMillis();
        if (remaining > 0L) {
            harness.hold(Snapshots.plains(), remaining);
        }
    }
}
