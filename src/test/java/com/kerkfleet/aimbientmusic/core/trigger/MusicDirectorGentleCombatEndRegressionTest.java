package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.InterruptionStyle;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;

/**
 * Gentle interruption must not replay a stored combat plan after the fight ends.
 */
class MusicDirectorGentleCombatEndRegressionTest {

    private static final long SEED = 32L;
    private static final long COMBAT_EXIT_QUIET_MILLIS = 8_000L;

    @Test
    @DisplayName("Gentle combat that ends mid-track does not start combat afterwards")
    void gentleCombatEndingMidTrackDoesNotStartCombatAfterward() {
        DirectorHarness harness = playingAmbient();
        String ambientTrack = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();

        harness.observe(combatSnapshot(harness));
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(ambientTrack, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(TransitionMode.START, harness.audio.lastOptions().transition());

        harness.hold(Snapshots.plains(), COMBAT_EXIT_QUIET_MILLIS);
        assertEquals(ambientTrack, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());

        harness.finishCurrentTrack();
        assertFalse(harness.director.looping());
        assertFalse(harness.audio.looping);
        assertFalse(lastRequest(harness).context().inCombat());
        assertEquals(PlaybackPriority.AMBIENT, lastRequest(harness).priority());
        assertTrue(harness.director.state() == MusicDirectorState.COOLDOWN
                || harness.director.state() == MusicDirectorState.IDLE
                || harness.director.state() == MusicDirectorState.PLAYING);

        if (harness.director.state() == MusicDirectorState.COOLDOWN) {
            harness.holdCurrent(harness.director.cooldownDurationMillis());
        }
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertFalse(harness.director.looping());
        assertFalse(lastRequest(harness).context().inCombat());
        assertFalse(lastRequest(harness).context().nearBoss());
        assertEquals(PlaybackPriority.AMBIENT, lastRequest(harness).priority());
        assertTrue(harness.audio.plays.size() > plays);
    }

    @Test
    @DisplayName("Gentle combat still active at track end continues combat")
    void gentleCombatStillActiveAtTrackEndContinuesCombat() {
        DirectorHarness harness = playingAmbient();
        String ambientTrack = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();

        harness.observe(combatSnapshot(harness));
        assertEquals(ambientTrack, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());

        harness.hold(combatSnapshot(harness), 1_000L);
        harness.finishCurrentTrack();
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.plays.size() > plays);
        assertTrue(harness.director.looping());
        assertTrue(harness.audio.lastOptions().loop());
        assertEquals(PlaybackPriority.COMBAT, lastRequest(harness).priority());
        assertTrue(lastRequest(harness).context().inCombat());
    }

    @Test
    @DisplayName("Balanced combat still crossfades while a track is playing")
    void balancedCombatStillCrossfades() {
        DirectorHarness harness = playingAmbient(InterruptionStyle.BALANCED);
        String first = harness.audio.currentTrackId;
        harness.observe(combatSnapshot(harness));
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.plays.size() >= 2);
        assertTrue(!first.equals(harness.audio.currentTrackId));
        assertEquals(TransitionMode.CROSSFADE, harness.audio.lastOptions().transition());
        assertTrue(harness.audio.lastOptions().loop());
    }

    private static DirectorHarness playingAmbient() {
        return playingAmbient(InterruptionStyle.GENTLE);
    }

    private static DirectorHarness playingAmbient(InterruptionStyle style) {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults()
                        .withInterruptionStyle(style)
                        .withMusicFrequency(MusicFrequency.CONTINUOUS));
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
}
