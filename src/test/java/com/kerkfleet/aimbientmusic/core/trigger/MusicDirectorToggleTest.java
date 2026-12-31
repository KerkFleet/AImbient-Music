package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;

/**
 * Fake-clock coverage for the player toggle: 2 s soft fade, no new selection
 * or generation while off, in-flight generation saved but not played, and
 * boss-lane resume on re-enable.
 */
class MusicDirectorToggleTest {

    private static final long SEED = 17L;

    @Test
    @DisplayName("Toggle off while a track plays fades out over 2000 ms with SOFT_INTERRUPT")
    void toggleOffFadesOutOverTwoSecondsWithSoftInterrupt() {
        DirectorHarness harness = playingAmbient();
        String playing = harness.audio.currentTrackId;

        harness.director.applyPlayerEnabled(false);

        assertEquals(1, harness.audio.fades.size());
        assertEquals(2_000L, harness.audio.fades.get(0).fadeMillis());
        assertEquals(FadeReason.SOFT_INTERRUPT, harness.audio.fades.get(0).reason());
        assertTrue(harness.audio.lastFadeWhilePlaying);
        assertEquals(playing, harness.audio.plays.get(harness.audio.plays.size() - 1).track().id());
        harness.clock.advance(2_000L);
        harness.observe(Snapshots.plains());
        assertTrue(harness.audio.plays.stream().noneMatch(play -> play.track().id().equals("forced")));
    }

    @Test
    @DisplayName("After the off fade no new track starts and generation records zero new calls")
    void afterOffFadeNoNewTrackOrGeneration() {
        DirectorHarness harness = playingAmbient();
        harness.generation.availability = GenerationAvailability.AVAILABLE;
        int plays = harness.audio.plays.size();
        int selects = harness.library.selectCount;
        int generations = harness.generation.requests.size();

        harness.director.applyPlayerEnabled(false);
        harness.hold(Snapshots.plains(), 5_000L);

        assertEquals(plays, harness.audio.plays.size());
        assertEquals(selects, harness.library.selectCount);
        assertEquals(generations, harness.generation.requests.size());
        assertFalse(harness.director.playerEnabled());
    }

    @Test
    @DisplayName("Toggle on restores the normal entry path and does not replay the faded track")
    void toggleOnResumesNormalEntryWithoutForcedReplay() {
        DirectorHarness harness = playingAmbient();
        String faded = harness.audio.currentTrackId;
        harness.director.applyPlayerEnabled(false);
        harness.hold(Snapshots.plains(), 2_000L);
        int playsWhileOff = harness.audio.plays.size();

        harness.director.applyPlayerEnabled(true);
        harness.hold(Snapshots.plains(), 8_000L);
        harness.completeEntryDelay();

        assertTrue(harness.director.playerEnabled());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.plays.size() > playsWhileOff);
        String resumed = harness.audio.plays.get(harness.audio.plays.size() - 1).track().id();
        assertFalse(faded.equals(resumed), "toggle on must not force-replay the faded track");
    }

    @Test
    @DisplayName("In-flight generation may finish and save while off, but is not played")
    void inFlightGenerationSavesButDoesNotPlayWhileOff() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.generation.availability = GenerationAvailability.AVAILABLE;
        harness.library.matchAvailable = false;
        harness.finishWarmup();
        harness.completeEntryDelay();
        harness.hold(Snapshots.plains(), 2_000L);
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertEquals(1, harness.generation.requests.size());

        harness.director.applyPlayerEnabled(false);
        harness.library.matchAvailable = true;
        harness.hold(Snapshots.plains(), 3_000L);

        assertTrue(harness.audio.plays.isEmpty());
        assertTrue(harness.generation.cancelled.isEmpty());
        assertEquals(1, harness.generation.requests.size());
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
    }

    @Test
    @DisplayName("Toggle during a boss fight fades boss music and re-enable resumes boss selection")
    void bossFightToggleFadesThenResumesBossSelection() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        ContextSnapshot boss = Snapshots.builder().bossBarVisible(true).build();
        harness.observe(boss);
        harness.hold(boss, 5_000L);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.BOSS, lastPriority(harness));
        String bossTrack = harness.audio.currentTrackId;

        harness.director.applyPlayerEnabled(false);
        assertEquals(2_000L, harness.audio.fades.get(harness.audio.fades.size() - 1).fadeMillis());
        assertEquals(FadeReason.SOFT_INTERRUPT, harness.audio.fades.get(harness.audio.fades.size() - 1).reason());
        harness.hold(boss, 3_000L);
        assertEquals(bossTrack, harness.audio.plays.get(harness.audio.plays.size() - 1).track().id());
        int playsWhileOff = harness.audio.plays.size();

        harness.director.applyPlayerEnabled(true);
        harness.observe(boss);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.plays.size() > playsWhileOff);
        assertEquals(PlaybackPriority.BOSS, lastPriority(harness));
        assertTrue(harness.audio.lastOptions().loop());
    }

    private static DirectorHarness playingAmbient() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.library.matchAvailable = true;
        harness.finishWarmup();
        harness.completeEntryDelay();
        harness.hold(Snapshots.plains(), 8_000L);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }

    private static PlaybackPriority lastPriority(DirectorHarness harness) {
        return harness.library.requests.get(harness.library.requests.size() - 1).priority();
    }
}
