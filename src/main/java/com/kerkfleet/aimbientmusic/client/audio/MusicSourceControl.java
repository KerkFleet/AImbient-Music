package com.kerkfleet.aimbientmusic.client.audio;

/**
 * Stops vanilla {@code MusicManager} playback. Implementations must tolerate a
 * missing sound system and must not stop the whole {@code SoundSource.MUSIC}
 * channel.
 */
public interface MusicSourceControl {

    void stopMusic();
}
