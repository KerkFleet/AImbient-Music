package com.kerkfleet.aimbientmusic.domain.models;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests that the shared seam enums and snapshot/options records keep the spec names.
 *
 * @author KerkFleet
 */
class SeamTypesTest {

    @Test
    @DisplayName("PlaybackPriority keeps the spec constants")
    void playbackPriorityConstants() {
        assertArrayEquals(
                new PlaybackPriority[] {
                    PlaybackPriority.AMBIENT,
                    PlaybackPriority.ELEVATED,
                    PlaybackPriority.COMBAT,
                    PlaybackPriority.BOSS
                },
                PlaybackPriority.values());
    }

    @Test
    @DisplayName("InterruptionStyle keeps the spec constants")
    void interruptionStyleConstants() {
        assertArrayEquals(
                new InterruptionStyle[] {
                    InterruptionStyle.GENTLE,
                    InterruptionStyle.BALANCED,
                    InterruptionStyle.RESPONSIVE
                },
                InterruptionStyle.values());
        assertEquals(InterruptionStyle.BALANCED, InterruptionStyle.parse("balanced").orElseThrow());
        assertEquals(InterruptionStyle.GENTLE, InterruptionStyle.RESPONSIVE.next());
    }

    @Test
    @DisplayName("TransitionMode, FadeReason, PlaybackEndReason, and GenerationAvailability keep spec constants")
    void remainingEnumConstants() {
        assertArrayEquals(
                new TransitionMode[] {
                    TransitionMode.START, TransitionMode.CROSSFADE, TransitionMode.LOOP_CONTINUE
                },
                TransitionMode.values());
        assertArrayEquals(
                new FadeReason[] {
                    FadeReason.TRACK_END,
                    FadeReason.SOFT_INTERRUPT,
                    FadeReason.HARD_STOP,
                    FadeReason.SESSION_END
                },
                FadeReason.values());
        assertArrayEquals(
                new PlaybackEndReason[] {
                    PlaybackEndReason.FINISHED, PlaybackEndReason.STOPPED, PlaybackEndReason.FAILED
                },
                PlaybackEndReason.values());
        assertArrayEquals(
                new GenerationAvailability[] {
                    GenerationAvailability.UNAVAILABLE, GenerationAvailability.AVAILABLE
                },
                GenerationAvailability.values());
    }

    @Test
    @DisplayName("PlaybackOptions and PlaybackSnapshot keep the spec fields")
    void playbackOptionsAndSnapshotFields() {
        PlaybackOptions options = new PlaybackOptions(TransitionMode.START, 4_000L, 1_000L, false);
        PlaybackSnapshot snapshot = new PlaybackSnapshot(true, false, "track-1", 1_250L);

        assertEquals(TransitionMode.START, options.transition());
        assertEquals(4_000L, options.fadeInMillis());
        assertEquals(1_000L, options.entryDelayMillis());
        assertFalse(options.loop());
        assertTrue(snapshot.playing());
        assertFalse(snapshot.paused());
        assertEquals("track-1", snapshot.trackId());
        assertEquals(1_250L, snapshot.positionMillis());
    }
}
