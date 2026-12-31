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

    /**
     * Shared flagged-track index. Default libraries ignore flags.
     *
     * @param index flagged ids and digests, or null to clear
     */
    default void setFlaggedTracks(FlaggedTrackIndex index) {
        // Fake and local test libraries do not exclude flags.
    }

    /**
     * SHA-256 of {@code trackId} when the library already knows the file.
     *
     * @param trackId library track id
     * @return digest, or empty when unknown
     */
    default Optional<String> sha256Of(String trackId) {
        return Optional.empty();
    }

    /**
     * True when the last {@link #select(TrackRequest)} found no playable track
     * only because every matching candidate is flagged.
     *
     * @return whether flags emptied an otherwise matching selection
     */
    default boolean lastSelectAllMatchingFlagged() {
        return false;
    }
}
