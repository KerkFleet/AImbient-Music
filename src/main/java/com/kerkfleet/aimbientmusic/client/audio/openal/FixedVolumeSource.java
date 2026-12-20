package com.kerkfleet.aimbientmusic.client.audio.openal;

/**
 * Constant Master/Music gains used when Minecraft sliders are unavailable.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class FixedVolumeSource implements VolumeSource {

    private final float master;
    private final float music;

    /**
     * Creates a fixed volume source.
     *
     * @param master master gain
     * @param music  music gain
     */
    public FixedVolumeSource(float master, float music) {
        this.master = master;
        this.music = music;
    }

    @Override
    public float master() {
        return master;
    }

    @Override
    public float music() {
        return music;
    }
}
