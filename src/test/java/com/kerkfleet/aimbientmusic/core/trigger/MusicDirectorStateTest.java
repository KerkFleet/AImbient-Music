package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;

/**
 * Fake-clock and fake-port tests for director states and play-now behavior.
 */
class MusicDirectorStateTest {

    private static final long SEED = 34L;

    @Test
    @DisplayName("Local match enters PLAYING on the same tick")
    void localMatchPlaysOnSameTick() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        harness.observe(nether());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
    }

    @Test
    @DisplayName("Async generation does not delay local playback")
    void generationDoesNotDelayLocalPlayback() {
        FakeGenerationPort generation = new FakeGenerationPort();
        generation.availability = GenerationAvailability.AVAILABLE;
        DirectorHarness harness = new DirectorHarness(SEED, DirectorSettings.defaults(), generation);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        harness.observe(nether());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertFalse(generation.requests.isEmpty());
        harness.completeEntryDelay();
        assertFalse(harness.audio.plays.isEmpty());
    }

    @Test
    @DisplayName("No match plus available generation loads, then times out to cooldown")
    void loadingTimesOutToCooldown() {
        FakeGenerationPort generation = new FakeGenerationPort();
        generation.availability = GenerationAvailability.AVAILABLE;
        DirectorHarness harness = new DirectorHarness(SEED, DirectorSettings.defaults(), generation);
        harness.library.matchAvailable = false;
        harness.finishWarmup();
        harness.observe(nether());
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());

        harness.hold(nether(), 30_000L);
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertTrue(harness.audio.plays.isEmpty());
    }

    @Test
    @DisplayName("FAILED playback never leaves the director stuck in PLAYING")
    void failedPlaybackDoesNotStickInPlaying() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        harness.observe(nether());
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());

        harness.library.matchAvailable = false;
        harness.audio.failCurrent();
        harness.observe(nether());
        assertTrue(harness.director.state() != MusicDirectorState.PLAYING
                || harness.director.waitingForEntryDelay());
        assertFalse(harness.library.unplayable.isEmpty());
        if (harness.director.state() == MusicDirectorState.PLAYING) {
            harness.completeEntryDelay();
            harness.audio.failCurrent();
            harness.observe(nether());
        }
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
    }

    private static ContextSnapshot nether() {
        return Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .build();
    }
}
