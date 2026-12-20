package com.kerkfleet.aimbientmusic.client.audio.openal;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;

/**
 * Reads Minecraft Master and Music sliders. Missing client state is treated as full volume.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class MinecraftVolumeSource implements VolumeSource {

    @Override
    public float master() {
        return slider(SoundSource.MASTER);
    }

    @Override
    public float music() {
        return slider(SoundSource.MUSIC);
    }

    private static float slider(SoundSource source) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.options == null) {
            return 1.0f;
        }
        return minecraft.options.getSoundSourceVolume(source);
    }
}
