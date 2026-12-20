package com.kerkfleet.aimbientmusic.foundation.infrastructure;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;

/**
 * Interface for the audio playback engine.
 * 
 * This interface abstracts the low-level audio playback functionality,
 * allowing for different implementations (Minecraft's sound system,
 * external audio libraries, etc.).
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface AudioEngine {

    /**
     * Plays an audio track.
     * 
     * @param track  the track to play
     * @param volume playback volume (0.0 to 1.0)
     * @param loop   whether to loop the track
     * @return future completing when playback starts
     */
    CompletableFuture<Void> play(IAudioTrack track, float volume, boolean loop);

    /**
     * Stops the currently playing track.
     * 
     * @return future completing when playback stops
     */
    CompletableFuture<Void> stop();

    /**
     * Stops the current clip and rejects a play that was already opening.
     *
     * Later {@link #play} calls are still accepted. The default stops once.
     */
    default void suppressPlayback() {
        CompletableFuture<Void> stopped = stop();
        if (stopped != null) {
            stopped.join();
        }
    }

    /**
     * Pauses the currently playing track.
     * 
     * @return future completing when playback pauses
     */
    CompletableFuture<Void> pause();

    /**
     * Resumes a paused track.
     * 
     * @return future completing when playback resumes
     */
    CompletableFuture<Void> resume();

    /**
     * Sets the playback volume.
     * 
     * @param volume the new volume (0.0 to 1.0)
     * @return future completing when volume is changed
     */
    CompletableFuture<Void> setVolume(float volume);

    /**
     * Fades in a track over the specified duration.
     * 
     * @param track          the track to fade in
     * @param durationMillis fade duration in milliseconds
     * @param targetVolume   target volume (0.0 to 1.0)
     * @return future completing when fade completes
     */
    CompletableFuture<Void> fadeIn(IAudioTrack track, long durationMillis, float targetVolume);

    /**
     * Fades out the current track over the specified duration.
     * 
     * @param durationMillis fade duration in milliseconds
     * @return future completing when fade completes
     */
    CompletableFuture<Void> fadeOut(long durationMillis);

    /**
     * Crossfades from the current track to a new track.
     * 
     * @param newTrack       the track to fade to
     * @param durationMillis crossfade duration in milliseconds
     * @param targetVolume   target volume for new track (0.0 to 1.0)
     * @return future completing when crossfade completes
     */
    CompletableFuture<Void> crossfade(IAudioTrack newTrack, long durationMillis, float targetVolume);

    /**
     * Gets the currently playing track.
     * 
     * @return optional containing current track, or empty if none playing
     */
    Optional<IAudioTrack> getCurrentTrack();

    /**
     * Gets the current playback state.
     * 
     * @return the current playback state
     */
    PlaybackState getPlaybackState();

    /**
     * Gets the current playback position in milliseconds.
     * 
     * @return position in milliseconds, or -1 if not applicable
     */
    long getCurrentPosition();

    /**
     * Gets the current playback volume.
     * 
     * @return volume (0.0 to 1.0)
     */
    float getCurrentVolume();

    /**
     * Checks if a track is currently playing.
     * 
     * @return true if audio is playing
     */
    boolean isPlaying();

    /**
     * Checks if playback is currently paused.
     * 
     * @return true if paused
     */
    boolean isPaused();

    /**
     * Checks if a fade operation is in progress.
     * 
     * @return true if fading
     */
    boolean isFading();

    /**
     * Gets the supported audio formats.
     * 
     * @return array of supported format extensions
     */
    String[] getSupportedFormats();

    /**
     * Preloads a track for faster playback.
     * 
     * @param track the track to preload
     * @return future completing when preload finishes
     */
    CompletableFuture<Void> preload(IAudioTrack track);

    /**
     * Unloads a preloaded track to free memory.
     * 
     * @param track the track to unload
     */
    void unload(IAudioTrack track);

    /**
     * Shuts down the audio engine and releases resources.
     */
    void shutdown();

    /**
     * Enumeration of possible playback states.
     */
    enum PlaybackState {
        STOPPED("stopped"),
        PLAYING("playing"),
        PAUSED("paused"),
        FADING_IN("fading_in"),
        FADING_OUT("fading_out"),
        CROSSFADING("crossfading"),
        LOADING("loading"),
        ERROR("error");

        private final String name;

        PlaybackState(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        public boolean isActive() {
            return this == PLAYING || this == FADING_IN || this == CROSSFADING;
        }

        public boolean isFading() {
            return this == FADING_IN || this == FADING_OUT || this == CROSSFADING;
        }
    }
}
