package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Empty combat selection must leave the playing ambient track and director
 * state alone when generation is unavailable, including after combat ends.
 * Uses a fake clock and a fixed seed.
 */
class MusicDirectorEmptyCombatMatchTest {

    private static final long SEED = 57L;

    @Test
    @DisplayName("Empty combat match keeps PLAYING and AMBIENT when generation is unavailable")
    void emptyCombatMatchKeepsPlayingAmbientWhenGenerationUnavailable() {
        FakeGenerationPort generation = new FakeGenerationPort();
        generation.availability = GenerationAvailability.UNAVAILABLE;
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS),
                generation);
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        String ambient = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();

        harness.library.matchAvailable = false;
        int requestsBeforeFight = harness.library.requests.size();
        harness.observe(combatSnapshot(harness));

        assertTrue(harness.library.requests.size() > requestsBeforeFight);
        assertEquals(PlaybackPriority.COMBAT, lastRequest(harness).priority());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        assertEquals(ambient, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertTrue(harness.audio.fades.isEmpty());
        assertTrue(generation.requests.isEmpty());
    }

    @Test
    @DisplayName("Empty combat match keeps the same ambient track playing after COMBAT_END")
    void emptyCombatMatchKeepsAmbientPlayingAfterCombatEnd() {
        FakeGenerationPort generation = new FakeGenerationPort();
        generation.availability = GenerationAvailability.UNAVAILABLE;
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS),
                generation);
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        String ambient = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();
        int played = harness.library.played.size();

        harness.library.matchAvailable = false;
        harness.observe(combatSnapshot(harness));
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        assertEquals(ambient, harness.audio.currentTrackId);

        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        harness.library.matchAvailable = true;
        harness.hold(Snapshots.plains(), 3_000L);

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        assertEquals(ambient, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(played, harness.library.played.size());
        assertTrue(harness.audio.fades.isEmpty());
        assertTrue(generation.requests.isEmpty());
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
