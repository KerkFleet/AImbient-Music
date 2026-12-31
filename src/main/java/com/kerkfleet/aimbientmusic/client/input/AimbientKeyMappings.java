package com.kerkfleet.aimbientmusic.client.input;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;

/**
 * Rebindable AImbient Music keys in the AImbient Music Controls category.
 * Toggle is handled in-world. The flag mapping is registered here; its action lands later.
 * {@code OPEN_STATUS} keeps {@code key.aimbientmusic.open_status} so saved
 * player bindings survive the default change from unbound to F8.
 */
public final class AimbientKeyMappings {

    public static final String CATEGORY = "key.categories.aimbientmusic";

    public static final KeyMapping TOGGLE = new KeyMapping(
            "key.aimbientmusic.toggle",
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_F6,
            CATEGORY);

    public static final KeyMapping FLAG_SKIP = new KeyMapping(
            "key.aimbientmusic.flag_skip",
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_F7,
            CATEGORY);

    public static final KeyMapping OPEN_STATUS = new KeyMapping(
            "key.aimbientmusic.open_status",
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_F8,
            CATEGORY);

    private AimbientKeyMappings() {
    }
}
