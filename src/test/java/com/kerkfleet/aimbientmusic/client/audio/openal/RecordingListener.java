package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.util.ArrayList;
import java.util.List;

import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;

/**
 * Captures playback start and end callbacks.
 */
final class RecordingListener implements PlaybackListener {

    final List<String> started = new ArrayList<>();
    final List<Ended> ended = new ArrayList<>();

    @Override
    public void onPlaybackStarted(String trackId) {
        started.add(trackId);
    }

    @Override
    public void onPlaybackEnded(String trackId, PlaybackEndReason reason) {
        ended.add(new Ended(trackId, reason));
    }

    record Ended(String trackId, PlaybackEndReason reason) {
    }
}
