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
     * <p>Precipitation {@code none} is always {@code clear}, including during
     * a global rain or thunder storm. Other precipitation keeps the previous
     * mapping: thunder first, then snow below {@code 0.15} temperature, else
     * rain.
     *
     * @param thundering         true when thundering
     * @param raining            true when raining
     * @param biomeTemperature   biome base temperature
     * @param biomePrecipitation {@code none}, {@code rain}, {@code snow}, or empty
     * @return thunderstorm, snow, rain, or clear
     */
    public static String weather(
            boolean thundering,
            boolean raining,
            float biomeTemperature,
            String biomePrecipitation) {
        if ("none".equals(biomePrecipitation)) {
            return "clear";
        }
        if (thundering) {
            return "thunderstorm";
        }
        if (raining) {
            return biomeTemperature < 0.15f ? "snow" : "rain";
        }
        return "clear";
    }

    /** Horizontal speed above this counts as exploring. */
    public static final double EXPLORING_SPEED_THRESHOLD = 0.01;

    /**
     * Ordered activity label. First true condition wins. Held items are not
     * inputs. Moving stays {@code exploring} on the wire.
     *
     * @param elytraFlying  true when fall-flying
     * @param flying        true when creative flying
     * @param sailing       true when passenger in a {@code Boat}
     * @param riding        true when mounted on a non-boat vehicle
     * @param swimming      true when swimming
     * @param fishing       true when a bobber is cast
     * @param sleeping      true when sleeping
     * @param sprinting     true when sprinting
     * @param movementSpeed horizontal speed
     * @return activity label
     */
    public static String activity(
            boolean elytraFlying,
            boolean flying,
            boolean sailing,
            boolean riding,
            boolean swimming,
            boolean fishing,
            boolean sleeping,
            boolean sprinting,
            double movementSpeed) {
        if (elytraFlying) {
            return "gliding";
        }
        if (flying) {
            return "flying";
        }
        if (sailing) {
            return "sailing";
        }
        if (riding) {
            return "riding";
        }
        if (swimming) {
            return "swimming";
        }
        if (fishing) {
            return "fishing";
        }
        if (sleeping) {
            return "sleeping";
        }
        if (sprinting || movementSpeed > EXPLORING_SPEED_THRESHOLD) {
            return "exploring";
        }
        return "idle";
    }
}
