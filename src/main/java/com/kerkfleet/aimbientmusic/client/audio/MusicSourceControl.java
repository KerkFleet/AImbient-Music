package com.kerkfleet.aimbientmusic.client.audio;

/**
 * Stops Minecraft's music channel. Implementations must tolerate a missing sound system.
 */
public interface MusicSourceControl {

    void stopMusic();
}
