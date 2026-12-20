package com.kerkfleet.aimbientmusic.generation;

/**
 * Non-mutating view of the last library select. The generation gate reads this
 * instead of calling {@code TrackLibraryPort.select} again, because
 * {@code CompositeTrackLibrary.select} starts downloads.
 */
public interface PlayableMatchSignal {

    /**
     * Whether the most recent library select returned a playable track.
     *
     * @return true when the last select was a playable match
     */
    boolean lastSelectHadPlayableMatch();
}
