package com.kerkfleet.aimbientmusic.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link ContextFingerprint}.
 *
 * @author KerkFleet
 */
class ContextFingerprintTest {

    @Test
    @DisplayName("structureId may be null")
    void structureIdIsNullable() {
        ContextFingerprint fingerprint = new ContextFingerprint(
                "overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);

        assertNull(fingerprint.structureId());
        assertEquals("overworld", fingerprint.dimension());
        assertEquals("minecraft:plains", fingerprint.biomeId());
    }

    @Test
    @DisplayName("biomeTags are copied and cannot be mutated through the fingerprint")
    void biomeTagsAreDefensivelyCopied() {
        Set<String> tags = new HashSet<>();
        tags.add("minecraft:is_forest");

        ContextFingerprint fingerprint = new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                tags,
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                "village");

        tags.add("minecraft:is_overworld");

        assertEquals(Set.of("minecraft:is_forest"), fingerprint.biomeTags());
        assertThrows(UnsupportedOperationException.class, () -> fingerprint.biomeTags().add("extra"));
        assertEquals("village", fingerprint.structureId());
    }

    @Test
    @DisplayName("null biomeTags become an empty set")
    void nullBiomeTagsBecomeEmpty() {
        ContextFingerprint fingerprint = new ContextFingerprint(
                "the_nether",
                "minecraft:nether_wastes",
                null,
                true,
                "night",
                "clear",
                "exploring",
                true,
                true,
                null);

        assertTrue(fingerprint.biomeTags().isEmpty());
        assertTrue(fingerprint.underground());
        assertTrue(fingerprint.inCombat());
        assertTrue(fingerprint.nearBoss());
        assertEquals("", fingerprint.bossEntityId());
        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, fingerprint.environment());
        assertEquals(null, fingerprint.biomeTemperature());
        assertEquals("", fingerprint.biomePrecipitation());
        assertEquals(false, fingerprint.bossBarActive());
        assertEquals(false, fingerprint.highAltitude());
        assertEquals(false, fingerprint.sheltered());
        assertEquals(false, fingerprint.deepUnderground());
        assertEquals(false, fingerprint.nearSettlement());
        assertEquals(false, fingerprint.raidActive());
        assertEquals(false, fingerprint.inDanger());
        assertEquals("", fingerprint.dangerReason());
        assertEquals(null, fingerprint.moonPhase());
    }

    @Test
    @DisplayName("legacy constructor derives underwater environment from swimming")
    void swimmingDerivesUnderwaterEnvironment() {
        ContextFingerprint fingerprint = new ContextFingerprint(
                "overworld",
                "minecraft:ocean",
                Set.of(),
                false,
                "day",
                "clear",
                "swimming",
                false,
                false,
                null);

        assertEquals("swimming", fingerprint.activity());
        assertEquals(ContextFingerprint.ENVIRONMENT_UNDERWATER, fingerprint.environment());
    }

    @Test
    @DisplayName("legacy constructor derives surface environment by default")
    void surfaceIsDefaultEnvironment() {
        ContextFingerprint fingerprint = new ContextFingerprint(
                "overworld",
                "minecraft:plains",
                Set.of(),
                false,
                "day",
                "clear",
                "sailing",
                false,
                false,
                null);

        assertEquals("sailing", fingerprint.activity());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, fingerprint.environment());
    }
}
