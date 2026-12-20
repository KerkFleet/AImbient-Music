package com.kerkfleet.aimbientmusic.client.audio;

import net.minecraft.client.Minecraft;

/**
 * Stops vanilla {@code MusicManager} playback once when AImbient takes ownership.
 * Does not stop the whole music channel, so discs, note blocks, and other mods'
 * MUSIC sounds keep playing. Failures are thrown to the caller, which logs them
 * and continues.
 */
public final class VanillaMusicSilencer implements MusicSourceControl {

    public static final VanillaMusicSilencer INSTANCE = new VanillaMusicSilencer();

    private VanillaMusicSilencer() {
    }

    @Override
    public void stopMusic() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return;
        }
        if (minecraft.getMusicManager() != null) {
            minecraft.getMusicManager().stopPlaying();
        }
    }
}
