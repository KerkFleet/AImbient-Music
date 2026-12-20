package com.kerkfleet.aimbientmusic.client.gather;

/**
 * Maps raw client values onto the labels stored on {@code ContextSnapshot}.
 */
public final class SnapshotLabels {

    private SnapshotLabels() {
    }

    /**
     * Maps Minecraft day time onto dawn, day, dusk, and night.
     *
     * @param gameTime world day time in ticks
     * @return dawn, day, dusk, or night
     */
    public static String timeOfDay(long gameTime) {
        long time = Math.floorMod(gameTime, 24000L);
        if (time < 1000L) {
            return "dawn";
        }
        if (time < 12000L) {
            return "day";
        }
        if (time < 13000L) {
            return "dusk";
        }
        return "night";
    }

    /**
     * Maps weather flags onto snapshot weather labels.
     *
     * @param thundering       true when thundering
     * @param raining          true when raining
     * @param biomeTemperature biome base temperature
     * @return thunderstorm, snow, rain, or clear
     */
    public static String weather(boolean thundering, boolean raining, float biomeTemperature) {
        if (thundering) {
            return "thunderstorm";
        }
        if (raining) {
            return biomeTemperature < 0.15f ? "snow" : "rain";
        }
        return "clear";
    }

    /**
     * Fallback activity label from movement flags when a strategy is not used.
     *
     * @param elytraFlying true when fall-flying
     * @param flying       true when creative flying
     * @param riding       true when mounted
     * @param swimming     true when swimming
     * @param sprinting    true when sprinting
     * @param movementSpeed horizontal speed
     * @return activity label
     */
    public static String activity(
            boolean elytraFlying,
            boolean flying,
            boolean riding,
            boolean swimming,
            boolean sprinting,
            double movementSpeed) {
        if (elytraFlying) {
            return "gliding";
        }
        if (flying) {
            return "flying";
        }
        if (riding) {
            return "riding";
        }
        if (swimming) {
            return "swimming";
        }
        if (sprinting || movementSpeed > 0.01) {
            return "exploring";
        }
        return "idle";
    }
}
