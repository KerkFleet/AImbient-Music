package com.kerkfleet.aimbientmusic.domain.models;

import java.util.Set;

/**
 * Immutable context used to request and tag library tracks.
 *
 * {@code structureId} is nullable. {@code biomeTags} is stored as an
 * unmodifiable copy so callers cannot mutate the fingerprint after creation.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record ContextFingerprint(
        String dimension,
        String biomeId,
        Set<String> biomeTags,
        boolean underground,
        String timeOfDay,
        String weather,
        String activity,
        boolean inCombat,
        boolean nearBoss,
        String structureId) {

    /**
     * Copies {@code biomeTags} into an unmodifiable set. A null set becomes empty.
     * {@code structureId} may stay null.
     */
    public ContextFingerprint {
        biomeTags = biomeTags == null ? Set.of() : Set.copyOf(biomeTags);
    }
}
