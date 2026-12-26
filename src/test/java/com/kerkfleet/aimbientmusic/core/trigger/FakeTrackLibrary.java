package com.kerkfleet.aimbientmusic.core.trigger;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * In-memory library for director tests. Never touches disk.
 */
final class FakeTrackLibrary implements TrackLibraryPort {

    boolean matchAvailable = true;
    int selectCount;
    final List<String> played = new ArrayList<>();
    final List<String> unplayable = new ArrayList<>();
    final List<TrackRequest> requests = new ArrayList<>();
    private int nextId = 1;
    private LibraryTrack nextTrack;

    void setNextTrack(LibraryTrack track) {
        this.nextTrack = track;
    }

    void offerMatch() {
        matchAvailable = true;
    }

    @Override
    public Optional<LibraryTrack> select(TrackRequest request) {
        selectCount++;
        requests.add(request);
        if (!matchAvailable) {
            return Optional.empty();
        }
        if (nextTrack != null) {
            LibraryTrack track = nextTrack;
            nextTrack = null;
            return Optional.of(track);
        }
        return Optional.of(trackFor(request.lengthBucket(), "track-" + nextId++));
    }

    @Override
    public void recordPlayed(String trackId) {
        played.add(trackId);
    }

    @Override
    public void markUnplayable(String trackId) {
        unplayable.add(trackId);
    }

    static LibraryTrack trackFor(TrackLengthBucket bucket, String id) {
        long duration = switch (bucket) {
            case SHORT -> 52_000L;
            case MEDIUM -> 105_000L;
            case LONG -> 165_000L;
            case EXTENDED -> 270_000L;
        };
        return new LibraryTrack(
                id,
                Path.of("fake", id + ".ogg"),
                duration,
                bucket,
                null,
                false,
                true);
    }
}
