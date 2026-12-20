package com.kerkfleet.aimbientmusic.domain.models;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * Library selection seam implemented by Spec 2.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface TrackLibraryPort {

    /**
     * Selects a local match for {@code request}.
     *
     * @param request context, bucket, priority, and loop flag
     * @return a matching track, or empty when no suitable local match exists
     */
    Optional<LibraryTrack> select(TrackRequest request);

    /**
     * Rung of the most recent {@link #select(TrackRequest)}, or empty when that
     * select was a no-match.
     *
     * @return 1-4, or empty for no-match
     */
    default OptionalInt lastSelectionRung() {
        return OptionalInt.empty();
    }

    /**
     * Records that {@code trackId} was played.
     *
     * @param trackId selected track id
     */
    void recordPlayed(String trackId);

    /**
     * Marks {@code trackId} unplayable for the current session.
     *
     * @param trackId failed track id
     */
    void markUnplayable(String trackId);
}
