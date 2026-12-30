package com.kerkfleet.aimbientmusic.client.input;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;

/**
 * Opens the status screen. Unbound by default so the mod does not take a movement key.
 * Players can bind it in Controls, or open the screen from Mods → Config.
 */
public final class AimbientKeyMappings {

    public static final String CATEGORY = "key.categories.aimbientmusic";

    public static final KeyMapping OPEN_STATUS = new KeyMapping(
            "key.aimbientmusic.open_status",
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            CATEGORY);

    private AimbientKeyMappings() {
    }
}
