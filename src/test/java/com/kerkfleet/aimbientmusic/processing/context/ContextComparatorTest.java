package com.kerkfleet.aimbientmusic.processing.context;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.processing.context.IContextComparator.ChangeMagnitude;

/**
 * Comprehensive tests for ContextComparator.
 * 
 * Tests context comparison logic, change detection, and similarity
 * calculations.
 * 
 * @author KerkFleet
 */
class ContextComparatorTest {

    @Mock
    private IGameContext oldContext;

    @Mock
    private IGameContext newContext;

    @Mock
    private IConfigurationManager configManager;

    private ContextComparator comparator;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);

        // Defaults match the algorithm: time, weather, health, and boss are triggers.
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.BIOME_CATEGORY_IS_TRIGGER)).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.DIMENSION_IS_TRIGGER)).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.HEIGHT_BAND_IS_TRIGGER)).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.IN_COMBAT_IS_TRIGGER)).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.NEARBY_STRUCTURE_IS_TRIGGER))
                .thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.TIME_OF_DAY_IS_TRIGGER)).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.WEATHER_IS_TRIGGER)).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.HEALTH_LEVEL_IS_TRIGGER)).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.NEAR_BOSS_IS_TRIGGER)).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.UNDERGROUND_IS_TRIGGER)).thenReturn(false);
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.CURRENT_ACTIVITY_IS_TRIGGER))
                .thenReturn(false);

        comparator = new ContextComparator(configManager);
    }

    @Test
    @DisplayName("Should throw when newContext is null")
    void shouldThrowWhenNewContextIsNull() {
        assertThrows(NullPointerException.class, () -> {
            comparator.compare(oldContext, null);
        });
    }

    @Test
    @DisplayName("Should handle null oldContext (first context)")
    void shouldHandleNullOldContext() {
        when(newContext.getBiomeCategory()).thenReturn(BiomeCategory.FOREST);
        when(newContext.getDimension()).thenReturn("overworld");
        when(newContext.getTimeOfDay()).thenReturn("day");
        when(newContext.getWeather()).thenReturn("clear");
        when(newContext.getHeightBand()).thenReturn("surface");
        when(newContext.isInCombat()).thenReturn(false);
        when(newContext.getNearbyStructure()).thenReturn(null);

        ContextComparison comparison = comparator.compare(null, newContext);

        assertNotNull(comparison);
        assertTrue(comparison.hasChanges(), "First context should have changes");
        assertEquals(ChangeMagnitude.MAJOR, comparison.getOverallMagnitude());
    }

    @Test
    @DisplayName("Should detect no changes when contexts are identical")
    void shouldDetectNoChangesWhenIdentical() {
        setupIdenticalContexts();

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertFalse(comparison.hasChanges(), "Identical contexts should have no changes");
        assertEquals(ChangeMagnitude.NONE, comparison.getOverallMagnitude());
    }

    @Test
    @DisplayName("Should detect biome changes")
    void shouldDetectBiomeChanges() {
        setupIdenticalContexts();
        when(newContext.getBiomeCategory()).thenReturn(BiomeCategory.DESERT);

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertTrue(comparison.hasPropertyChanged("biomeCategory"));
        assertTrue(comparison.hasChanges());
    }

    @Test
    @DisplayName("Should detect dimension changes")
    void shouldDetectDimensionChanges() {
        setupIdenticalContexts();
        when(newContext.getDimension()).thenReturn("the_nether");

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertTrue(comparison.hasPropertyChanged("dimension"));
        assertEquals(ChangeMagnitude.MAJOR, comparison.getOverallMagnitude());
    }

    @Test
    @DisplayName("Should detect combat changes")
    void shouldDetectCombatChanges() {
        setupIdenticalContexts();
        when(newContext.isInCombat()).thenReturn(true);

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertTrue(comparison.hasPropertyChanged("inCombat"));
        assertEquals(ChangeMagnitude.CRITICAL, comparison.getOverallMagnitude());
    }

    @Test
    @DisplayName("Should detect height band changes")
    void shouldDetectHeightBandChanges() {
        setupIdenticalContexts();
        when(newContext.getHeightBand()).thenReturn("deepslate");

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertTrue(comparison.hasPropertyChanged("heightBand"));
        assertTrue(comparison.getTriggerProperties().contains("heightBand"));
    }

    @Test
    @DisplayName("Should detect structure changes")
    void shouldDetectStructureChanges() {
        setupIdenticalContexts();
        when(oldContext.getNearbyStructure()).thenReturn(null);
        when(newContext.getNearbyStructure()).thenReturn("minecraft:village");

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertTrue(comparison.hasPropertyChanged("nearbyStructure"));
        assertTrue(comparison.getTriggerProperties().contains("nearbyStructure"));
    }

    @Test
    @DisplayName("Should calculate similarity score correctly")
    void shouldCalculateSimilarityScore() {
        setupIdenticalContexts();

        double similarity = comparator.calculateSimilarity(oldContext, newContext);

        assertEquals(1.0, similarity, 0.01, "Identical contexts should have similarity of 1.0");
    }

    @Test
    @DisplayName("Should calculate lower similarity for different contexts")
    void shouldCalculateLowerSimilarityForDifferentContexts() {
        setupIdenticalContexts();
        when(newContext.getBiomeCategory()).thenReturn(BiomeCategory.DESERT);
        when(newContext.getDimension()).thenReturn("the_nether");

        double similarity = comparator.calculateSimilarity(oldContext, newContext);

        assertTrue(similarity < 1.0, "Different contexts should have similarity < 1.0");
        assertTrue(similarity > 0.0, "Should still have some similarity");
    }

    @Test
    @DisplayName("Should return 0.0 similarity for null contexts")
    void shouldReturnZeroSimilarityForNullContexts() {
        assertEquals(0.0, comparator.calculateSimilarity(null, null));
        assertEquals(0.0, comparator.calculateSimilarity(oldContext, null));
        assertEquals(0.0, comparator.calculateSimilarity(null, newContext));
    }

    @Test
    @DisplayName("Should identify changed properties correctly")
    void shouldIdentifyChangedPropertiesCorrectly() {
        setupIdenticalContexts();
        when(newContext.getBiomeCategory()).thenReturn(BiomeCategory.SWAMP);
        when(newContext.getWeather()).thenReturn("rain");

        var changedProps = comparator.getChangedProperties(oldContext, newContext);

        assertEquals(2, changedProps.size());
        assertTrue(changedProps.contains("biomeCategory"));
        assertTrue(changedProps.contains("weather"));
    }

    @Test
    @DisplayName("Should determine correct magnitude for critical changes")
    void shouldDetermineCriticalMagnitude() {
        setupIdenticalContexts();
        when(newContext.isInCombat()).thenReturn(true);

        ChangeMagnitude magnitude = comparator.getChangeMagnitude(oldContext, newContext);

        assertEquals(ChangeMagnitude.CRITICAL, magnitude);
    }

    @Test
    @DisplayName("Should determine correct magnitude for major changes")
    void shouldDetermineMajorMagnitude() {
        setupIdenticalContexts();
        when(newContext.getDimension()).thenReturn("the_end");

        ChangeMagnitude magnitude = comparator.getChangeMagnitude(oldContext, newContext);

        assertEquals(ChangeMagnitude.MAJOR, magnitude);
    }

    @Test
    @DisplayName("Should determine correct magnitude for moderate changes")
    void shouldDetermineModerateMagnitude() {
        setupIdenticalContexts();
        when(newContext.getHeightBand()).thenReturn("mountains");

        ChangeMagnitude magnitude = comparator.getChangeMagnitude(oldContext, newContext);

        assertEquals(ChangeMagnitude.MODERATE, magnitude);
    }

    @Test
    @DisplayName("Should determine correct magnitude for minor changes")
    void shouldDetermineMinorMagnitude() {
        setupIdenticalContexts();
        when(newContext.getWeather()).thenReturn("rain");

        ChangeMagnitude magnitude = comparator.getChangeMagnitude(oldContext, newContext);

        assertEquals(ChangeMagnitude.MINOR, magnitude);
    }

    @Test
    @DisplayName("Should detect significant changes correctly")
    void shouldDetectSignificantChanges() {
        setupIdenticalContexts();

        assertFalse(comparator.hasSignificantChanges(oldContext, newContext));

        when(newContext.getBiomeCategory()).thenReturn(BiomeCategory.FROZEN);
        assertTrue(comparator.hasSignificantChanges(oldContext, newContext));
    }

    @Test
    @DisplayName("Should handle null oldContext in hasSignificantChanges")
    void shouldHandleNullInHasSignificantChanges() {
        assertTrue(comparator.hasSignificantChanges(null, newContext),
                "First context should be considered significant");
    }

    @Test
    @DisplayName("Should respect configuration for trigger-worthy properties")
    void shouldRespectConfigurationForTriggerWorthyProperties() {
        // Test with custom configuration where weather is trigger-worthy
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.WEATHER_IS_TRIGGER)).thenReturn(true);

        setupIdenticalContexts();
        when(newContext.getWeather()).thenReturn("rain");

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertTrue(comparison.hasPropertyChanged("weather"));
        assertTrue(comparison.getTriggerProperties().contains("weather"),
                "Weather should be trigger-worthy when configured");
    }

    @Test
    @DisplayName("Should respect configuration for non-trigger-worthy properties")
    void shouldRespectConfigurationForNonTriggerWorthyProperties() {
        // Test with custom configuration where biome is not trigger-worthy
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.BIOME_CATEGORY_IS_TRIGGER))
                .thenReturn(false);

        setupIdenticalContexts();
        when(newContext.getBiomeCategory()).thenReturn(BiomeCategory.DESERT);

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertTrue(comparison.hasPropertyChanged("biomeCategory"));
        assertFalse(comparison.getTriggerProperties().contains("biomeCategory"),
                "Biome should not be trigger-worthy when configured as false");
    }

    @Test
    @DisplayName("Should detect health and boss changes as trigger-worthy")
    void shouldDetectHealthAndBossChanges() {
        setupIdenticalContexts();
        when(newContext.getHealthLevel()).thenReturn("critical");
        when(newContext.isNearBoss()).thenReturn(true);

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertTrue(comparison.hasPropertyChanged("healthLevel"));
        assertTrue(comparison.hasPropertyChanged("nearBoss"));
        assertTrue(comparison.getTriggerProperties().contains("healthLevel"));
        assertTrue(comparison.getTriggerProperties().contains("nearBoss"));
        assertEquals(ChangeMagnitude.CRITICAL, comparison.getOverallMagnitude());
        assertTrue(comparator.getChangedProperties(oldContext, newContext).contains("healthLevel"));
        assertTrue(comparator.getChangedProperties(oldContext, newContext).contains("nearBoss"));
        assertTrue(comparator.hasSignificantChanges(oldContext, newContext));
    }

    @Test
    @DisplayName("Should treat time and weather as triggers by default")
    void shouldTreatTimeAndWeatherAsTriggers() {
        setupIdenticalContexts();
        when(newContext.getTimeOfDay()).thenReturn("dusk");
        when(newContext.getWeather()).thenReturn("rain");

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertTrue(comparison.getTriggerProperties().contains("timeOfDay"));
        assertTrue(comparison.getTriggerProperties().contains("weather"));
    }

    @Test
    @DisplayName("Should allow time and weather triggers to be configured off")
    void shouldAllowTimeAndWeatherToBeDisabled() {
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.TIME_OF_DAY_IS_TRIGGER)).thenReturn(false);
        when(configManager.getConfig(MusicConfigDefaults.ContextComparison.WEATHER_IS_TRIGGER)).thenReturn(false);
        setupIdenticalContexts();
        when(newContext.getTimeOfDay()).thenReturn("night");
        when(newContext.getWeather()).thenReturn("thunder");

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertTrue(comparison.hasPropertyChanged("timeOfDay"));
        assertFalse(comparison.getTriggerProperties().contains("timeOfDay"));
        assertFalse(comparison.getTriggerProperties().contains("weather"));
    }

    @Test
    @DisplayName("Should use path defaults when trigger flags are unstubbed")
    void shouldUseDefaultsWhenTriggerFlagsAreUnstubbed() {
        IConfigurationManager blankConfig = org.mockito.Mockito.mock(IConfigurationManager.class);
        ContextComparator fresh = new ContextComparator(blankConfig);
        when(oldContext.getHealthLevel()).thenReturn("high");
        when(newContext.getHealthLevel()).thenReturn("critical");
        when(newContext.isNearBoss()).thenReturn(true);

        ContextComparison comparison = fresh.compare(oldContext, newContext);

        assertTrue(comparison.getTriggerProperties().contains("healthLevel"));
        assertTrue(comparison.getTriggerProperties().contains("nearBoss"));
        assertEquals(ChangeMagnitude.CRITICAL, comparison.getOverallMagnitude());
        assertEquals(ChangeMagnitude.CRITICAL, fresh.getChangeMagnitude(oldContext, newContext));
    }

    @Test
    @DisplayName("Should not treat leaving combat as a trigger")
    void shouldNotTreatCombatExitAsTrigger() {
        setupIdenticalContexts();
        when(oldContext.isInCombat()).thenReturn(true);
        when(newContext.isInCombat()).thenReturn(false);

        ContextComparison comparison = comparator.compare(oldContext, newContext);

        assertTrue(comparison.hasPropertyChanged("inCombat"));
        assertFalse(comparison.getTriggerProperties().contains("inCombat"));
        assertFalse(comparison.getPropertyChange("inCombat").orElseThrow().isTriggerWorthy());
    }

    private void setupIdenticalContexts() {
        // Set up identical values for comparison
        when(oldContext.getBiomeCategory()).thenReturn(BiomeCategory.FOREST);
        when(newContext.getBiomeCategory()).thenReturn(BiomeCategory.FOREST);

        when(oldContext.getDimension()).thenReturn("overworld");
        when(newContext.getDimension()).thenReturn("overworld");

        when(oldContext.getTimeOfDay()).thenReturn("day");
        when(newContext.getTimeOfDay()).thenReturn("day");

        when(oldContext.getWeather()).thenReturn("clear");
        when(newContext.getWeather()).thenReturn("clear");

        when(oldContext.getHeightBand()).thenReturn("surface");
        when(newContext.getHeightBand()).thenReturn("surface");

        when(oldContext.isInCombat()).thenReturn(false);
        when(newContext.isInCombat()).thenReturn(false);

        when(oldContext.getNearbyStructure()).thenReturn(null);
        when(newContext.getNearbyStructure()).thenReturn(null);

        when(oldContext.isUnderground()).thenReturn(false);
        when(newContext.isUnderground()).thenReturn(false);

        when(oldContext.getCurrentActivity()).thenReturn("idle");
        when(newContext.getCurrentActivity()).thenReturn("idle");

        when(oldContext.getHealthLevel()).thenReturn("high");
        when(newContext.getHealthLevel()).thenReturn("high");

        when(oldContext.isNearBoss()).thenReturn(false);
        when(newContext.isNearBoss()).thenReturn(false);
    }
}
