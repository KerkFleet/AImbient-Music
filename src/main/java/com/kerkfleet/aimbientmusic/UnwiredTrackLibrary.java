package com.kerkfleet.aimbientmusic;

import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Empty library used until Spec 2 wiring lands.
 *
 * Selection always misses. This class never opens files or spends credits.
 */
final class UnwiredTrackLibrary implements TrackLibraryPort {

    @Override
    public Optional<LibraryTrack> select(TrackRequest request) {
        return Optional.empty();
    }

    @Override
    public void recordPlayed(String trackId) {
        // No local catalog is wired yet.
    }

    @Override
    public void markUnplayable(String trackId) {
        // No local catalog is wired yet.
    }
}
