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
 * {@code BossHealthOverlay.events} is not public in 1.20.1, so this probe
 * uses the mapped field and treats a missing overlay as no bar.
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
            BossHealthOverlay overlay = minecraft.gui.getBossOverlay();
            Field eventsField = BossHealthOverlay.class.getDeclaredField("events");
            if (!eventsField.trySetAccessible()) {
                return false;
            }
            Object events = eventsField.get(overlay);
            if (events instanceof Map<?, ?> map) {
                return !map.isEmpty();
            }
            return false;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            LOGGER.debug("Could not read boss overlay: {}", failure.getMessage());
            return false;
        }
    }
}
