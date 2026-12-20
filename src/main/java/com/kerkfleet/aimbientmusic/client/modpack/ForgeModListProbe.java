package com.kerkfleet.aimbientmusic.client.modpack;

import com.kerkfleet.aimbientmusic.AImbientMusic;

import net.minecraftforge.fml.ModList;

/**
 * Reads Forge's mod list. A missing list or a failed lookup does not crash.
 */
public final class ForgeModListProbe implements ModLoadedProbe {

    @Override
    public boolean isLoaded(String modId) {
        if (modId == null || modId.isBlank()) {
            return false;
        }
        try {
            ModList mods = ModList.get();
            return mods != null && mods.isLoaded(modId);
        } catch (Throwable failure) {
            AImbientMusic.LOGGER.debug("Forge mod list check failed for {}: {}", modId, failure.toString());
            return false;
        }
    }
}
