package com.kerkfleet.aimbientmusic.strategy.triggers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.DetectedTrigger;
import com.kerkfleet.aimbientmusic.domain.models.ITrigger;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;

/**
 * Contract tests for the nine property trigger detectors.
 */
class PropertyTriggerDetectorTest {

    private IConfigurationManager configManager;

    @BeforeEach
    void setUp() {
        configManager = configReturningDefaults();
    }

    @Test
    @DisplayName("Boss proximity fires only when a boss appears")
    void bossProximityFiresOnEntryOnly() {
        BossProximityTriggerDetector detector = new BossProximityTriggerDetector(configManager);

        DetectedTrigger entered = detected(detector.detect(false, true));
        assertEquals(TriggerType.BOSS_PROXIMITY, entered.getType());
        assertEquals(100, entered.getPriority());
        assertEquals(1.0d, entered.getProbability(), 0.0001d);
        assertTrue(entered.isPreemptive());
        assertTrue(entered.shouldStopCurrentMusic());
        assertTrue(entered.shouldStartNewMusic());
        assertEquals("nearBoss", entered.getChangedProperty());

        assertTrue(detector.detect(true, false).isEmpty());
        assertTrue(detector.detect(false, false).isEmpty());
    }

    @Test
    @DisplayName("Combat start fires only when combat begins")
    void combatFiresOnEntryOnly() {
        CombatStartTriggerDetector detector = new CombatStartTriggerDetector(configManager);

        DetectedTrigger entered = detected(detector.detect(false, true));
        assertEquals(TriggerType.COMBAT_START, entered.getType());
        assertEquals(80, entered.getPriority());
        assertEquals(0.5d, entered.getProbability(), 0.0001d);
        assertTrue(entered.isPreemptive());
        assertTrue(detector.detect(true, false).isEmpty());
    }

    @Test
    @DisplayName("Critical health fires only when entering critical")
    void criticalHealthFiresOnEntryOnly() {
        CriticalHealthTriggerDetector detector = new CriticalHealthTriggerDetector(configManager);

        DetectedTrigger entered = detected(detector.detect("high", "Critical"));
        assertEquals(TriggerType.CRITICAL_HEALTH, entered.getType());
        assertEquals(70, entered.getPriority());
        assertEquals(0.7d, entered.getProbability(), 0.0001d);
        assertTrue(entered.isPreemptive());
        assertTrue(detector.detect("critical", "high").isEmpty());
        assertTrue(detector.detect("low", "medium").isEmpty());
    }

    @Test
    @DisplayName("Dimension change fires when the dimension value changes")
    void dimensionFiresOnAnyChange() {
        DimensionChangeTriggerDetector detector = new DimensionChangeTriggerDetector(configManager);

        DetectedTrigger changed = detected(detector.detect("overworld", "nether"));
        assertEquals(TriggerType.DIMENSION_CHANGE, changed.getType());
        assertEquals(60, changed.getPriority());
        assertEquals(0.8d, changed.getProbability(), 0.0001d);
        assertTrue(changed.isPreemptive());
        assertTrue(detector.detect("overworld", "overworld").isEmpty());
    }

    @Test
    @DisplayName("Structure discovery fires only from empty to a new id")
    void structureFiresFromEmptyToId() {
        StructureDiscoveryTriggerDetector detector = new StructureDiscoveryTriggerDetector(configManager);

        DetectedTrigger found = detected(detector.detect(null, "minecraft:village"));
        assertEquals(TriggerType.STRUCTURE_DISCOVERY, found.getType());
        assertEquals(40, found.getPriority());
        assertEquals(0.2d, found.getProbability(), 0.0001d);
        assertFalse(found.isPreemptive());
        assertTrue(detector.detect("  ", "minecraft:fortress").isPresent());
        assertTrue(detector.detect("minecraft:village", "minecraft:fortress").isEmpty());
        assertTrue(detector.detect("minecraft:village", null).isEmpty());
        assertTrue(detector.detect(null, "   ").isEmpty());
    }

    @Test
    @DisplayName("Biome and height fire when the category or band changes")
    void biomeAndHeightFireOnChange() {
        BiomeChangeTriggerDetector biome = new BiomeChangeTriggerDetector(configManager);
        HeightChangeTriggerDetector height = new HeightChangeTriggerDetector(configManager);

        DetectedTrigger biomeChange = detected(biome.detect(BiomeCategory.FOREST, BiomeCategory.DESERT));
        assertEquals(TriggerType.BIOME_CHANGE, biomeChange.getType());
        assertEquals(30, biomeChange.getPriority());
        assertEquals(0.1d, biomeChange.getProbability(), 0.0001d);
        assertFalse(biomeChange.isPreemptive());
        assertTrue(biome.detect(BiomeCategory.FOREST, BiomeCategory.FOREST).isEmpty());

        DetectedTrigger heightChange = detected(height.detect("surface", "sky"));
        assertEquals(TriggerType.HEIGHT_CHANGE, heightChange.getType());
        assertEquals(20, heightChange.getPriority());
        assertFalse(heightChange.isPreemptive());
        assertTrue(height.detect("surface", "surface").isEmpty());
    }

    @Test
    @DisplayName("Weather fires when the weather value changes")
    void weatherFiresOnChange() {
        WeatherChangeTriggerDetector detector = new WeatherChangeTriggerDetector(configManager);

        DetectedTrigger changed = detected(detector.detect("clear", "rain"));
        assertEquals(TriggerType.WEATHER_CHANGE, changed.getType());
        assertEquals(15, changed.getPriority());
        assertEquals(0.1d, changed.getProbability(), 0.0001d);
        assertFalse(changed.isPreemptive());
        assertTrue(detector.detect("rain", "clear").isPresent());
        assertTrue(detector.detect("clear", "clear").isEmpty());
    }

    @Test
    @DisplayName("Time change fires only on major boundaries and sleep skips")
    void timeFiresOnMajorBoundariesOnly() {
        TimeChangeTriggerDetector detector = new TimeChangeTriggerDetector(configManager);

        assertEquals(TriggerType.TIME_CHANGE, detected(detector.detect("day", "dusk")).getType());
        assertTrue(detector.detect("dusk", "night").isPresent());
        assertTrue(detector.detect("night", "dawn").isPresent());
        assertTrue(detector.detect("day", "night").isPresent());
        assertTrue(detector.detect("dusk", "dawn").isPresent());
        assertTrue(detector.detect("Day", "Dusk").isPresent());

        assertTrue(detector.detect("dawn", "day").isEmpty());
        assertTrue(detector.detect("night", "day").isEmpty());
        assertTrue(detector.detect("dawn", "night").isEmpty());
        assertTrue(detector.detect("day", "day").isEmpty());

        DetectedTrigger major = detected(detector.detect("day", "dusk"));
        assertEquals(10, major.getPriority());
        assertEquals(0.1d, major.getProbability(), 0.0001d);
        assertFalse(major.isPreemptive());
    }

    @Test
    @DisplayName("Probability at or below zero or NaN keeps the detector quiet")
    void nonPositiveProbabilityStaysQuiet() {
        assertTrue(new BiomeChangeTriggerDetector(
                configWith(MusicConfigDefaults.Triggers.BIOME_CHANGE_PROBABILITY, 0.0d))
                .detect(BiomeCategory.FOREST, BiomeCategory.DESERT).isEmpty());
        assertTrue(new BiomeChangeTriggerDetector(
                configWith(MusicConfigDefaults.Triggers.BIOME_CHANGE_PROBABILITY, -0.2d))
                .detect(BiomeCategory.FOREST, BiomeCategory.DESERT).isEmpty());
        assertTrue(new TimeChangeTriggerDetector(configWith(MusicConfigDefaults.Triggers.TIME_CHANGE_PROBABILITY,
                Double.NaN)).detect("day", "dusk").isEmpty());
        assertTrue(new CombatStartTriggerDetector(
                configWith(MusicConfigDefaults.Triggers.COMBAT_START_PROBABILITY, 1.0d))
                .detect(false, true).isPresent());
    }

    private static DetectedTrigger detected(Optional<ITrigger> trigger) {
        assertTrue(trigger.isPresent());
        assertTrue(trigger.get() instanceof DetectedTrigger);
        return (DetectedTrigger) trigger.get();
    }

    @SuppressWarnings("unchecked")
    private static IConfigurationManager configReturningDefaults() {
        IConfigurationManager configManager = mock(IConfigurationManager.class);
        when(configManager.getConfig(any())).thenAnswer(invocation -> {
            ConfigPath<?> path = invocation.getArgument(0);
            return path.getDefaultValue();
        });
        return configManager;
    }

    @SuppressWarnings("unchecked")
    private static IConfigurationManager configWith(ConfigPath<?> override, Object value) {
        IConfigurationManager configManager = mock(IConfigurationManager.class);
        when(configManager.getConfig(any())).thenAnswer(invocation -> {
            ConfigPath<?> path = invocation.getArgument(0);
            if (override.equals(path)) {
                return value;
            }
            return path.getDefaultValue();
        });
        return configManager;
    }
}
