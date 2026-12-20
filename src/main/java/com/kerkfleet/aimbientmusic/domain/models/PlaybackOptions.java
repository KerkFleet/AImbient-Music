package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Playback parameters chosen by Spec 1 and honored by Spec 2.
 *
 * {@code fadeInMillis} is the fade-in of the new track: {@link TransitionMode#START}
 * fades from silence, {@link TransitionMode#CROSSFADE} overlaps the old slot.
 * {@code entryDelayMillis} is silence before the new track starts.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record PlaybackOptions(
        TransitionMode transition,
        long fadeInMillis,
        long entryDelayMillis,
        boolean loop) {
}
