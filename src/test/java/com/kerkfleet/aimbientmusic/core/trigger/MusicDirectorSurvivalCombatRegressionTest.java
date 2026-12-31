package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;

/**
 * Two nearby hostiles plus a client-visible hit must preempt ambient playback.
 * Uses a fake clock and a fixed seed.
 */
class MusicDirectorSurvivalCombatRegressionTest {

    private static final long SEED = 19L;

    @Test
    @DisplayName("Two nearby hostiles and a recent hit crossfade ambient into combat")
    void twoHostilesAndRecentHitCrossfadeIntoCombat() {
        DirectorHarness harness = playingAmbient();
        String ambient = harness.audio.currentTrackId;
        int ambientPlays = harness.audio.plays.size();

        harness.observe(survivalFight(harness));

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.plays.size() > ambientPlays);
        assertNotEquals(ambient, harness.audio.currentTrackId);
        assertEquals(TransitionMode.CROSSFADE, harness.audio.lastOptions().transition());
        assertTrue(harness.director.looping());
        assertEquals(PlaybackPriority.COMBAT, lastRequest(harness).priority());
        assertTrue(lastRequest(harness).context().inCombat());
    }

    @Test
    @DisplayName("Combat end after the quiet window fades combat music out")
    void combatEndFadesOutAfterQuietWindow() {
        DirectorHarness harness = playingAmbient();
        harness.observe(survivalFight(harness));
        assertEquals(PlaybackPriority.COMBAT, lastRequest(harness).priority());
        int plays = harness.audio.plays.size();

        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        if (harness.director.state() == MusicDirectorState.PLAYING) {
            long remaining = DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS
                    - harness.director.combatPlayElapsedMillis();
            if (remaining > 0L) {
                harness.hold(Snapshots.plains(), remaining);
            }
        }

        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(1, harness.audio.fades.size());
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

    private static ContextSnapshot survivalFight(DirectorHarness harness) {
        return Snapshots.builder()
                .health(14.0f)
                .lastDamageTakenMillis(harness.clock.millis())
                .nearbyHostiles(2, 6.0)
                .recentMobDamageHp(6.0f)
                .build();
    }

    private static TrackRequest lastRequest(DirectorHarness harness) {
        return harness.library.requests.get(harness.library.requests.size() - 1);
    }
}
