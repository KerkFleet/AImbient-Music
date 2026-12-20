package com.kerkfleet.aimbientmusic.client.audio.openal;

/**
 * Mutable Master/Music sliders for gain tests.
 */
final class MutableVolumeSource implements VolumeSource {

    private float master;
    private float music;

    MutableVolumeSource(float master, float music) {
        this.master = master;
        this.music = music;
    }

    void set(float master, float music) {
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
