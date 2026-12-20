package com.kerkfleet.aimbientmusic;

import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;

/**
 * Silent playback port used until Spec 2 wiring lands.
 *
 * Calls stay on the tick thread and never decode audio or touch OpenAL.
 */
final class UnwiredAudioPlayback implements AudioPlaybackPort {

    private PlaybackListener listener;
    private boolean paused;

    @Override
    public void play(LibraryTrack track, PlaybackOptions options) {
        if (listener != null && track != null) {
            listener.onPlaybackStarted(track.id());
        }
    }

    @Override
    public void setLooping(boolean loop) {
        // Looping is applied when a real engine is wired.
    }

    @Override
    public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
        // Nothing is playing on the unwired port.
    }

    @Override
    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    @Override
    public void setDucked(boolean ducked) {
        // Ducking is applied when a real engine is wired.
    }

    @Override
    public void stopAll(FadeReason reason) {
        paused = false;
    }

    @Override
    public PlaybackSnapshot snapshot() {
        return new PlaybackSnapshot(false, paused, null, 0L);
    }

    @Override
    public void setListener(PlaybackListener listener) {
        this.listener = listener;
    }
}
