package com.kerkfleet.aimbientmusic.client.gather;

import java.lang.reflect.Field;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Reads whether the client boss overlay currently shows a bar.
 * The overlay map field is not public, and the production jar is
 * reobfuscated, so this probe finds the map by type instead of by the
 * official field name.
 */
@OnlyIn(Dist.CLIENT)
public final class BossBarVisibility {

    private static final Logger LOGGER = LogManager.getLogger(BossBarVisibility.class);

    private BossBarVisibility() {
    }

    /**
     * Returns true when at least one boss bar is visible.
     *
     * @param minecraft client instance
     * @return true when a boss bar is visible
     */
    public static boolean isVisible(Minecraft minecraft) {
        if (minecraft == null) {
            return false;
        }
        try {
            return overlayHasVisibleBar(minecraft.gui.getBossOverlay());
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not read boss overlay: {}", failure.getMessage());
            return false;
        }
    }

    /**
     * Returns true when the overlay object holds a non-empty map of bars.
     * Field lookup uses the map type so reobfuscation cannot break the probe.
     *
     * @param overlay boss overlay or a test double
     * @return true when a bar map is present and non-empty
     */
    static boolean overlayHasVisibleBar(Object overlay) {
        if (overlay == null) {
            return false;
        }
        try {
            for (Field field : overlay.getClass().getDeclaredFields()) {
                if (!Map.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                if (!field.trySetAccessible()) {
                    continue;
                }
                Object value = field.get(overlay);
                if (value instanceof Map<?, ?> map) {
                    return !map.isEmpty();
                }
            }
            return false;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            LOGGER.debug("Could not read boss overlay bars: {}", failure.getMessage());
            return false;
        }
    }
}
