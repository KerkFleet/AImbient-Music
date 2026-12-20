package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable client-safe observation consumed by {@link ContextStabilizer}.
 *
 * Damage timestamps use the same millisecond clock injected into the
 * stabilizer. A negative timestamp means no damage has been recorded.
 * {@code nearestHostileDistance} is {@link Double#POSITIVE_INFINITY} when no
 * hostile is nearby. {@code structureDataAvailable} is false when the client
 * level exposes no structure starts.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record ContextSnapshot(
        String sessionId,
        String dimension,
        String biomeId,
        Set<String> biomeTags,
        int y,
        int skyLight,
        boolean canSeeSky,
        boolean underground,
        String timeOfDay,
        String weather,
        String activity,
        boolean elytraFlying,
        boolean mounted,
        float health,
        long lastDamageTakenMillis,
        long lastDamageDealtMillis,
        int nearbyHostileCount,
        double nearestHostileDistance,
        boolean bossBarVisible,
        boolean nearbyBossEntity,
        List<StructureSighting> structures,
        boolean structureDataAvailable,
        boolean paused) {

    /**
     * Copies collections and rejects missing identity fields.
     */
    public ContextSnapshot {
        sessionId = requireText(sessionId, "sessionId");
        dimension = requireText(dimension, "dimension");
        biomeId = requireText(biomeId, "biomeId");
        timeOfDay = requireText(timeOfDay, "timeOfDay");
        weather = requireText(weather, "weather");
        activity = requireText(activity, "activity");
        biomeTags = biomeTags == null ? Set.of() : Set.copyOf(biomeTags);
        structures = structures == null ? List.of() : List.copyOf(structures);
        if (nearbyHostileCount < 0) {
            nearbyHostileCount = 0;
        }
        if (Double.isNaN(nearestHostileDistance) || nearestHostileDistance < 0.0) {
            nearestHostileDistance = Double.POSITIVE_INFINITY;
        }
    }

    /**
     * Returns true when a hostile is within {@code maxDistance} blocks.
     *
     * @param maxDistance inclusive distance in blocks
     * @return true when a nearby hostile is inside the radius
     */
    public boolean hostileWithin(double maxDistance) {
        return nearbyHostileCount > 0 && nearestHostileDistance <= maxDistance;
    }

    /**
     * Returns true when a client-safe boss signal is present.
     *
     * @return true when a boss bar is visible or a boss entity is nearby
     */
    public boolean bossSignalPresent() {
        return bossBarVisible || nearbyBossEntity;
    }

    private static String requireText(String value, String name) {
        Objects.requireNonNull(value, name + " cannot be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
        return value;
    }
}
