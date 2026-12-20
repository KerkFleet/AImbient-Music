package com.kerkfleet.aimbientmusic.client.audio;

import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;

/**
 * Stops {@code SoundSource.MUSIC} through the live client. Failures are thrown to the caller,
 * which logs them and continues.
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
        SoundManager soundManager = minecraft.getSoundManager();
        if (soundManager != null) {
            soundManager.stop(null, SoundSource.MUSIC);
        }
        if (minecraft.getMusicManager() != null) {
            minecraft.getMusicManager().stopPlaying();
        }
    }
}
