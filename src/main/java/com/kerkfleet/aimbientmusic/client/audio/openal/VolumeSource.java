package com.kerkfleet.aimbientmusic.client.audio.openal;

/**
 * Minecraft Master and Music slider values in {@code [0, 1]}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface VolumeSource {

    /**
     * Master slider.
     *
     * @return master gain
     */
    float master();

    /**
     * Music slider.
     *
     * @return music gain
     */
    float music();
}
