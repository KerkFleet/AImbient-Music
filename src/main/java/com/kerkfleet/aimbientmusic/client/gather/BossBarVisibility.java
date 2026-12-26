package com.kerkfleet.aimbientmusic.client.gather;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.BossEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Reads whether the client boss overlay currently shows a bar.
 * The overlay map field is not public, and the production jar is
 * reobfuscated, so this probe finds the map by type instead of by the
 * official field name. Raid classification reads each bar's name and color
 * from that same map.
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
     * Returns true when a visible bar is a pillager raid.
     *
     * @param minecraft client instance
     * @return true when a raid bar is visible
     */
    public static boolean raidActive(Minecraft minecraft) {
        if (minecraft == null) {
            return false;
        }
        try {
            return overlayHasRaidBar(minecraft.gui.getBossOverlay());
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not classify boss overlay: {}", failure.getMessage());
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
        Map<?, ?> bars = overlayBars(overlay);
        return bars != null && !bars.isEmpty();
    }

    /**
     * Returns true when any visible bar classifies as a raid.
     *
     * @param overlay boss overlay or a test double
     * @return true when a raid bar is present
     */
    static boolean overlayHasRaidBar(Object overlay) {
        Map<?, ?> bars = overlayBars(overlay);
        if (bars == null || bars.isEmpty()) {
            return false;
        }
        for (Object value : bars.values()) {
            BarIdentity identity = barIdentity(value);
            if (RaidBossBarClassifier.raidActive(identity.name(), identity.color())) {
                return true;
            }
        }
        return false;
    }

    static Map<?, ?> overlayBars(Object overlay) {
        if (overlay == null) {
            return null;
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
                    return map;
                }
            }
            return null;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            LOGGER.debug("Could not read boss overlay bars: {}", failure.getMessage());
            return null;
        }
    }

    static BarIdentity barIdentity(Object bar) {
        if (bar == null) {
            return new BarIdentity("", "");
        }
        if (bar instanceof BossEvent event) {
            return new BarIdentity(barName(event.getName()), colorName(event.getColor()));
        }
        return new BarIdentity(invokeName(bar), invokeColor(bar));
    }

    private static String barName(Component name) {
        if (name == null) {
            return "";
        }
        if (name.getContents() instanceof TranslatableContents translated) {
            String key = translated.getKey();
            if (key != null && !key.isBlank()) {
                return key;
            }
        }
        String text = name.getString();
        return text == null ? "" : text;
    }

    private static String colorName(BossEvent.BossBarColor color) {
        if (color == null) {
            return "";
        }
        String name = color.getName();
        return name == null ? "" : name;
    }

    private static String invokeName(Object bar) {
        Object value = invoke(bar, "getName");
        if (value instanceof Component component) {
            return barName(component);
        }
        return value == null ? "" : String.valueOf(value);
    }

    private static String invokeColor(Object bar) {
        Object value = invoke(bar, "getColor");
        if (value instanceof BossEvent.BossBarColor color) {
            return colorName(color);
        }
        if (value == null) {
            return "";
        }
        Object named = invoke(value, "getName");
        return named == null ? String.valueOf(value) : String.valueOf(named);
    }

    private static Object invoke(Object target, String method) {
        try {
            Method found = target.getClass().getMethod(method);
            return found.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            LOGGER.debug("Could not read boss bar {}: {}", method, failure.getMessage());
            return null;
        }
    }

    record BarIdentity(String name, String color) {
    }
}
