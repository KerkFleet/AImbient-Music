package com.kerkfleet.aimbientmusic.client.gather;

import java.util.List;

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
     * Canonical activity labels emitted by the client, in priority order.
     * Empty string stays allowed on the wire and is not listed here.
     */
    public static final List<String> CANONICAL_ACTIVITIES = List.of(
            "gliding",
            "flying",
            "sailing",
            "minecart",
            "horse",
            "strider",
            "pig",
            "riding",
            "swimming",
            "fishing",
            "sleeping",
            "sneaking",
            "building",
            "mining",
            "exploring",
            "idle");

    /**
     * Maps a vehicle entity type onto a mount label. Boats stay {@code sailing}
     * through the sailing flag and never reach this helper.
     *
     * @param entityTypeId vehicle type id, or empty when unknown
     * @return minecart, horse, strider, pig, or riding
     */
    public static String vehicleActivity(String entityTypeId) {
        String path = entityPath(entityTypeId);
        if (path.isEmpty()) {
            return "riding";
        }
        if (path.contains("minecart")) {
            return "minecart";
        }
        if (path.equals("horse")
                || path.equals("donkey")
                || path.equals("mule")
                || path.equals("camel")
                || path.equals("llama")
                || path.equals("trader_llama")) {
            return "horse";
        }
        if (path.equals("strider")) {
            return "strider";
        }
        if (path.equals("pig")) {
            return "pig";
        }
        return "riding";
    }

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
        return activity(
                elytraFlying,
                flying,
                sailing,
                riding ? "riding" : "",
                swimming,
                fishing,
                sleeping,
                false,
                false,
                false,
                sprinting,
                movementSpeed);
    }

    /**
     * Ordered activity label with split mounts, sustained sneaking, building,
     * and mining. First true condition wins.
     *
     * @param elytraFlying  true when fall-flying
     * @param flying        true when creative flying
     * @param sailing       true when passenger in a {@code Boat}
     * @param vehicleLabel  minecart, horse, strider, pig, riding, or empty
     * @param swimming      true when swimming
     * @param fishing       true when a bobber is cast
     * @param sleeping      true when sleeping
     * @param sneaking      true when sustained sneaking is active
     * @param building      true when the building window is active
     * @param mining        true when the mining window is active
     * @param sprinting     true when sprinting
     * @param movementSpeed horizontal speed
     * @return activity label
     */
    public static String activity(
            boolean elytraFlying,
            boolean flying,
            boolean sailing,
            String vehicleLabel,
            boolean swimming,
            boolean fishing,
            boolean sleeping,
            boolean sneaking,
            boolean building,
            boolean mining,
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
        if (vehicleLabel != null && !vehicleLabel.isBlank()) {
            return vehicleLabel;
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
        if (sneaking) {
            return "sneaking";
        }
        if (building) {
            return "building";
        }
        if (mining) {
            return "mining";
        }
        if (sprinting || movementSpeed > EXPLORING_SPEED_THRESHOLD) {
            return "exploring";
        }
        return "idle";
    }

    private static String entityPath(String entityTypeId) {
        if (entityTypeId == null || entityTypeId.isBlank()) {
            return "";
        }
        String trimmed = entityTypeId.trim();
        int colon = trimmed.indexOf(':');
        if (colon >= 0 && colon + 1 < trimmed.length()) {
            return trimmed.substring(colon + 1);
        }
        return trimmed;
    }
}
