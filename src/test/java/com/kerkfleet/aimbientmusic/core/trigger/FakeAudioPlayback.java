package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.ArrayList;
import java.util.List;

import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;

/**
 * Records playback calls for director tests.
 */
final class FakeAudioPlayback implements AudioPlaybackPort {

    final List<PlayCall> plays = new ArrayList<>();
    final List<FadeCall> fades = new ArrayList<>();
    final List<Boolean> duckedHistory = new ArrayList<>();
    final List<Boolean> pausedHistory = new ArrayList<>();
    boolean looping;
    boolean ducked;
    boolean paused;
    PlaybackListener listener;
    String currentTrackId;
    int completedLoops;
    boolean lastFadeWhilePlaying;
    long positionMillis;

    @Override
    public void play(LibraryTrack track, PlaybackOptions options) {
        plays.add(new PlayCall(track, options));
        currentTrackId = track.id();
        looping = options.loop();
        completedLoops = 0;
        positionMillis = 0L;
        if (listener != null) {
            listener.onPlaybackStarted(track.id());
        }
    }

    @Override
    public void setLooping(boolean loop) {
        looping = loop;
    }

    @Override
    public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
        lastFadeWhilePlaying = currentTrackId != null;
        fades.add(new FadeCall(fadeMillis, reason));
        endCurrent(PlaybackEndReason.STOPPED);
    }

    @Override
    public void setPaused(boolean paused) {
        this.paused = paused;
        pausedHistory.add(paused);
    }

    @Override
    public void setDucked(boolean ducked) {
        this.ducked = ducked;
        duckedHistory.add(ducked);
    }

    @Override
    public void stopAll(FadeReason reason) {
        endCurrent(PlaybackEndReason.STOPPED);
    }

    @Override
    public PlaybackSnapshot snapshot() {
        return new PlaybackSnapshot(
                currentTrackId != null, paused, currentTrackId, positionMillis, completedLoops);
    }

    @Override
    public void setListener(PlaybackListener listener) {
        this.listener = listener;
    }

    void finishCurrent() {
        endCurrent(PlaybackEndReason.FINISHED);
    }

    /**
     * Records one internal loop wrap without ending the track.
     *
     * <p>Production playback keeps a cumulative frame count across wraps.
     * Position is left unchanged so tests can report that non-resetting value,
     * including the wrap tick that still sits near the previous loop end.
     */
    void wrapOnce() {
        if (currentTrackId != null && looping) {
            completedLoops++;
        }
    }

    /**
     * Reports playback position. Production uses a cumulative frame count that
     * does not reset on wrap; after the loop cap the snapshot is absolute from
     * the start of playback.
     *
     * @param millis playback position in milliseconds
     */
    void setAbsolutePositionMillis(long millis) {
        positionMillis = Math.max(0L, millis);
    }

    /**
     * Advances cumulative playback position without wrapping back to zero.
     *
     * @param millis milliseconds to add
     */
    void advancePositionMillis(long millis) {
        if (millis > 0L) {
            positionMillis += millis;
        }
    }

    void failCurrent() {
        endCurrent(PlaybackEndReason.FAILED);
    }

    PlaybackOptions lastOptions() {
        if (plays.isEmpty()) {
            return null;
        }
        return plays.get(plays.size() - 1).options;
    }

    private void endCurrent(PlaybackEndReason reason) {
        if (currentTrackId == null) {
            return;
        }
        String ended = currentTrackId;
        currentTrackId = null;
        completedLoops = 0;
        positionMillis = 0L;
        if (listener != null) {
            listener.onPlaybackEnded(ended, reason);
        }
    }

    record PlayCall(LibraryTrack track, PlaybackOptions options) {
    }

    record FadeCall(long fadeMillis, FadeReason reason) {
    }
}
