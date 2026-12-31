package com.kerkfleet.aimbientmusic.generation;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.domain.models.FlaggedTrackIndex;

/**
 * Records the last {@link TrackLibraryPort#select(TrackRequest)} outcome without
 * selecting again. {@link #recordPlayed(String)} notifies a track-start listener
 * so the generation gate can separate requests.
 */
public final class LastSelectLibrary implements TrackLibraryPort, PlayableMatchSignal {

    private final TrackLibraryPort inner;
    private Runnable trackStarted = () -> {
    };
    private boolean lastSelectHadPlayableMatch;
    private boolean lastSelectAllMatchingFlagged;
    private OptionalInt lastSelectionRung = OptionalInt.empty();

    /**
     * Wraps {@code inner} and records each select result.
     *
     * @param inner library that performs the real select
     */
    public LastSelectLibrary(TrackLibraryPort inner) {
        this.inner = Objects.requireNonNull(inner, "inner cannot be null");
    }

    /**
     * Listener invoked after a successful {@link #recordPlayed(String)}.
     *
     * @param trackStarted callback, or null to clear
     */
    public void setTrackStartedListener(Runnable trackStarted) {
        this.trackStarted = trackStarted == null ? () -> {
        } : trackStarted;
    }

    @Override
    public Optional<LibraryTrack> select(TrackRequest request) {
        Optional<LibraryTrack> match = inner.select(request);
        lastSelectHadPlayableMatch = match != null && match.isPresent();
        lastSelectAllMatchingFlagged = inner.lastSelectAllMatchingFlagged();
        if (!lastSelectHadPlayableMatch) {
            lastSelectionRung = OptionalInt.empty();
            return match;
        }
        lastSelectionRung = inner.lastSelectionRung();
        return match;
    }

    @Override
    public void recordPlayed(String trackId) {
        inner.recordPlayed(trackId);
        trackStarted.run();
    }

    @Override
    public void markUnplayable(String trackId) {
        inner.markUnplayable(trackId);
    }

    @Override
    public void setFlaggedTracks(FlaggedTrackIndex index) {
        inner.setFlaggedTracks(index);
    }

    @Override
    public Optional<String> sha256Of(String trackId) {
        return inner.sha256Of(trackId);
    }

    @Override
    public boolean lastSelectAllMatchingFlagged() {
        return lastSelectAllMatchingFlagged;
    }

    @Override
    public boolean lastSelectHadPlayableMatch() {
        return lastSelectHadPlayableMatch;
    }

    @Override
    public OptionalInt lastSelectionRung() {
        return lastSelectionRung;
    }
}
