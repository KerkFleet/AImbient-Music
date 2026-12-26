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
 * Combat and boss starts crossfade over a playing ambient track.
 * Uses a fake clock and a fixed seed.
 */
class MusicDirectorCombatCrossfadeTest {

    private static final long COMBAT_SEED = 41L;
    private static final long BOSS_SEED = 42L;

    @Test
    @DisplayName("Combat start crossfades while an ambient track is playing")
    void combatStartCrossfadesWhileAmbientPlays() {
        DirectorHarness harness = playingAmbient(COMBAT_SEED);
        String ambient = harness.audio.currentTrackId;
        int ambientPlays = harness.audio.plays.size();
        assertEquals(TransitionMode.START, harness.audio.lastOptions().transition());

        harness.observe(combatSnapshot(harness));

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.plays.size() > ambientPlays);
        assertNotEquals(ambient, harness.audio.currentTrackId);
        assertEquals(TransitionMode.CROSSFADE, harness.audio.lastOptions().transition());
        assertTrue(harness.audio.lastOptions().loop());
        assertTrue(harness.director.looping());
        assertEquals(PlaybackPriority.COMBAT, lastRequest(harness).priority());
        long fade = harness.audio.lastOptions().fadeInMillis();
        assertTrue(fade >= MusicDirector.COMBAT_INTERRUPT_FADE_MIN_MILLIS
                && fade <= MusicDirector.COMBAT_INTERRUPT_FADE_MAX_MILLIS, "combat fade " + fade);
    }

    @Test
    @DisplayName("Boss start crossfades while an ambient track is playing")
    void bossStartCrossfadesWhileAmbientPlays() {
        DirectorHarness harness = playingAmbient(BOSS_SEED);
        String ambient = harness.audio.currentTrackId;
        int ambientPlays = harness.audio.plays.size();
        ContextSnapshot boss = Snapshots.builder().bossBarVisible(true).build();

        harness.observe(boss);
        harness.hold(boss, ContextStabilizer.BOSS_HOLD_MILLIS);

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.plays.size() > ambientPlays);
        assertNotEquals(ambient, harness.audio.currentTrackId);
        assertEquals(TransitionMode.CROSSFADE, harness.audio.lastOptions().transition());
        assertTrue(harness.audio.lastOptions().loop());
        assertTrue(harness.director.looping());
        assertEquals(PlaybackPriority.BOSS, lastRequest(harness).priority());
        long fade = harness.audio.lastOptions().fadeInMillis();
        assertTrue(fade >= MusicDirector.BOSS_INTERRUPT_FADE_MIN_MILLIS
                && fade <= MusicDirector.BOSS_INTERRUPT_FADE_MAX_MILLIS, "boss fade " + fade);
    }

    private static DirectorHarness playingAmbient(long seed) {
        DirectorHarness harness = new DirectorHarness(
                seed,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS));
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
