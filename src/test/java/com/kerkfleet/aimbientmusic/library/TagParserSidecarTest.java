package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Sidecar loading for optional fingerprint keys.
 */
class TagParserSidecarTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("JSON sidecar without optional keys uses spec defaults")
    void jsonSidecarWithoutOptionalKeysUsesDefaults() throws Exception {
        Path sidecar = tempDir.resolve("legacy.json");
        Files.writeString(sidecar, """
                {
                  "dimension": "minecraft:overworld",
                  "biomeId": "minecraft:forest",
                  "biomeTags": ["forest"],
                  "underground": false,
                  "timeOfDay": "day",
                  "weather": "rain",
                  "activity": "exploring",
                  "inCombat": false,
                  "nearBoss": false,
                  "structureId": null
                }
                """, StandardCharsets.UTF_8);

        ContextFingerprint tags = TagParser.fromJsonFile(sidecar);

        assertEquals("minecraft:forest", tags.biomeId());
        assertEquals("", tags.bossEntityId());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, tags.environment());
        assertNull(tags.biomeTemperature());
        assertEquals("", tags.biomePrecipitation());
        assertFalse(tags.bossBarActive());
        assertFalse(tags.highAltitude());
        assertFalse(tags.sheltered());
        assertFalse(tags.deepUnderground());
    }

    @Test
    @DisplayName("JSON sidecar with optional camelCase keys loads those values")
    void jsonSidecarWithOptionalKeysLoadsValues() throws Exception {
        Path sidecar = tempDir.resolve("phase1c.json");
        Files.writeString(sidecar, """
                {
                  "dimension": "minecraft:overworld",
                  "biomeId": "minecraft:jagged_peaks",
                  "biomeTags": ["mountain"],
                  "underground": false,
                  "timeOfDay": "day",
                  "weather": "clear",
                  "activity": "sailing",
                  "inCombat": false,
                  "nearBoss": true,
                  "structureId": null,
                  "bossEntityId": "minecraft:ender_dragon",
                  "environment": "SURFACE",
                  "biomeTemperature": 0.0,
                  "biomePrecipitation": "snow",
                  "bossBarActive": true,
                  "highAltitude": true,
                  "sheltered": false,
                  "deepUnderground": false
                }
                """, StandardCharsets.UTF_8);

        ContextFingerprint tags = TagParser.fromJsonFile(sidecar);

        assertEquals("sailing", tags.activity());
        assertEquals("minecraft:ender_dragon", tags.bossEntityId());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, tags.environment());
        assertEquals(0.0d, tags.biomeTemperature());
        assertEquals("snow", tags.biomePrecipitation());
        assertTrue(tags.bossBarActive());
        assertTrue(tags.highAltitude());
        assertFalse(tags.sheltered());
        assertFalse(tags.deepUnderground());
    }

    @Test
    @DisplayName("JSON sidecar accepts snake_case optional keys")
    void jsonSidecarAcceptsSnakeCaseOptionalKeys() throws Exception {
        Path sidecar = tempDir.resolve("snake.json");
        Files.writeString(sidecar, """
                {
                  "dimension": "minecraft:overworld",
                  "biomeId": "minecraft:dripstone_caves",
                  "biomeTags": ["cave"],
                  "underground": true,
                  "timeOfDay": "night",
                  "weather": "clear",
                  "activity": "exploring",
                  "inCombat": false,
                  "nearBoss": false,
                  "structureId": null,
                  "boss_entity_id": "",
                  "environment": "CAVE",
                  "biome_temperature": 0.8,
                  "biome_precipitation": "rain",
                  "boss_bar_active": false,
                  "high_altitude": false,
                  "sheltered": false,
                  "deep_underground": true
                }
                """, StandardCharsets.UTF_8);

        ContextFingerprint tags = TagParser.fromJsonFile(sidecar);

        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, tags.environment());
        assertEquals(0.8d, tags.biomeTemperature());
        assertEquals("rain", tags.biomePrecipitation());
        assertTrue(tags.deepUnderground());
    }

    @Test
    @DisplayName("properties sidecar without optional keys uses spec defaults")
    void propertiesSidecarWithoutOptionalKeysUsesDefaults() throws Exception {
        Path sidecar = tempDir.resolve("legacy.properties");
        Files.writeString(sidecar, """
                dimension=overworld
                biomeId=minecraft:plains
                underground=false
                timeOfDay=day
                weather=clear
                currentActivity=swimming
                inCombat=false
                nearBoss=false
                """, StandardCharsets.UTF_8);

        ContextFingerprint tags = TagParser.fromProperties(sidecar);

        assertEquals("swimming", tags.activity());
        assertEquals("", tags.bossEntityId());
        assertEquals(ContextFingerprint.ENVIRONMENT_UNDERWATER, tags.environment());
        assertNull(tags.biomeTemperature());
        assertEquals("", tags.biomePrecipitation());
        assertFalse(tags.bossBarActive());
        assertFalse(tags.highAltitude());
        assertFalse(tags.sheltered());
        assertFalse(tags.deepUnderground());
    }

    @Test
    @DisplayName("properties sidecar with optional keys loads those values")
    void propertiesSidecarWithOptionalKeysLoadsValues() throws Exception {
        Path sidecar = tempDir.resolve("phase1c.properties");
        Files.writeString(sidecar, """
                dimension=overworld
                biomeId=minecraft:snowy_plains
                underground=false
                timeOfDay=day
                weather=snow
                currentActivity=exploring
                inCombat=false
                nearBoss=false
                bossEntityId=minecraft:polar_bear
                environment=SURFACE
                biomeTemperature=-0.2
                biomePrecipitation=snow
                bossBarActive=true
                highAltitude=false
                sheltered=true
                deepUnderground=false
                """, StandardCharsets.UTF_8);

        ContextFingerprint tags = TagParser.fromProperties(sidecar);

        assertEquals("minecraft:polar_bear", tags.bossEntityId());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, tags.environment());
        assertEquals(-0.2d, tags.biomeTemperature());
        assertEquals("snow", tags.biomePrecipitation());
        assertTrue(tags.bossBarActive());
        assertTrue(tags.sheltered());
        assertFalse(tags.deepUnderground());
    }
}
