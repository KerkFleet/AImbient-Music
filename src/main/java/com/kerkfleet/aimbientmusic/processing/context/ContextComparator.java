package com.kerkfleet.aimbientmusic.processing.context;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Basic implementation of IContextComparator that compares game contexts.
 * 
 * This implementation provides straightforward context comparison by checking
 * each property for equality and categorizing changes based on their
 * significance to the music algorithm.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ContextComparator implements IContextComparator {

    private final IConfigurationManager configManager;

    /**
     * Creates a new ContextComparator with configuration support.
     * 
     * @param configManager the configuration manager for trigger property settings
     */
    public ContextComparator(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
    }

    @Override
    public ContextComparison compare(IGameContext oldContext, IGameContext newContext) {
        Objects.requireNonNull(newContext, "newContext cannot be null");

        // If no old context, everything is "new"
        if (oldContext == null) {
            return createInitialContextComparison(newContext);
        }

        // Build property changes map
        Map<String, PropertyChange> propertyChanges = new HashMap<>();
        Set<String> triggerProperties = new HashSet<>();

        // Compare all relevant properties
        compareProperty("biomeCategory", oldContext.getBiomeCategory(), newContext.getBiomeCategory(),
                propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.BIOME_CATEGORY_IS_TRIGGER));
        compareProperty("dimension", oldContext.getDimension(), newContext.getDimension(),
                propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.DIMENSION_IS_TRIGGER));
        compareProperty("timeOfDay", oldContext.getTimeOfDay(), newContext.getTimeOfDay(),
                propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.TIME_OF_DAY_IS_TRIGGER));
        compareProperty("weather", oldContext.getWeather(), newContext.getWeather(),
                propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.WEATHER_IS_TRIGGER));
        compareProperty("heightBand", oldContext.getHeightBand(), newContext.getHeightBand(),
                propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.HEIGHT_BAND_IS_TRIGGER));
        compareProperty("inCombat", oldContext.isInCombat(), newContext.isInCombat(),
                propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.IN_COMBAT_IS_TRIGGER)
                        && !oldContext.isInCombat() && newContext.isInCombat());
        compareProperty("nearbyStructure", oldContext.getNearbyStructure(), newContext.getNearbyStructure(),
                propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.NEARBY_STRUCTURE_IS_TRIGGER)
                        && isBlank(oldContext.getNearbyStructure())
                        && !isBlank(newContext.getNearbyStructure()));
        compareProperty("underground", oldContext.isUnderground(), newContext.isUnderground(),
                propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.UNDERGROUND_IS_TRIGGER));
        compareProperty("currentActivity", oldContext.getCurrentActivity(), newContext.getCurrentActivity(),
                propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.CURRENT_ACTIVITY_IS_TRIGGER));
        compareProperty("healthLevel", oldContext.getHealthLevel(), newContext.getHealthLevel(),
                propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.HEALTH_LEVEL_IS_TRIGGER)
                        && isCriticalHealth(newContext.getHealthLevel())
                        && !isCriticalHealth(oldContext.getHealthLevel()));
        compareProperty("nearBoss", oldContext.isNearBoss(), newContext.isNearBoss(),
                propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.NEAR_BOSS_IS_TRIGGER)
                        && !oldContext.isNearBoss() && newContext.isNearBoss());

        // Calculate overall magnitude
        ChangeMagnitude magnitude = calculateMagnitude(propertyChanges, triggerProperties);

        // Calculate similarity score
        double similarityScore = calculateSimilarity(newContext, oldContext);

        return new ContextComparison(
                oldContext,
                newContext,
                propertyChanges,
                magnitude,
                similarityScore,
                triggerProperties);
    }

    @Override
    public boolean hasSignificantChanges(IGameContext oldContext, IGameContext newContext) {
        if (oldContext == null) {
            return true; // First context is always significant
        }

        // Quick check for major properties
        return !Objects.equals(oldContext.getBiomeCategory(), newContext.getBiomeCategory())
                || !Objects.equals(oldContext.getDimension(), newContext.getDimension())
                || oldContext.isInCombat() != newContext.isInCombat()
                || !Objects.equals(oldContext.getHeightBand(), newContext.getHeightBand())
                || !Objects.equals(oldContext.getNearbyStructure(), newContext.getNearbyStructure())
                || !Objects.equals(oldContext.getTimeOfDay(), newContext.getTimeOfDay())
                || !Objects.equals(oldContext.getWeather(), newContext.getWeather())
                || !Objects.equals(oldContext.getHealthLevel(), newContext.getHealthLevel())
                || oldContext.isNearBoss() != newContext.isNearBoss();
    }

    @Override
    public Set<String> getChangedProperties(IGameContext oldContext, IGameContext newContext) {
        if (oldContext == null) {
            return Set.of(); // No previous context to compare
        }

        Set<String> changedProps = new HashSet<>();

        if (!Objects.equals(oldContext.getBiomeCategory(), newContext.getBiomeCategory())) {
            changedProps.add("biomeCategory");
        }
        if (!Objects.equals(oldContext.getDimension(), newContext.getDimension())) {
            changedProps.add("dimension");
        }
        if (!Objects.equals(oldContext.getTimeOfDay(), newContext.getTimeOfDay())) {
            changedProps.add("timeOfDay");
        }
        if (!Objects.equals(oldContext.getWeather(), newContext.getWeather())) {
            changedProps.add("weather");
        }
        if (!Objects.equals(oldContext.getHeightBand(), newContext.getHeightBand())) {
            changedProps.add("heightBand");
        }
        if (oldContext.isInCombat() != newContext.isInCombat()) {
            changedProps.add("inCombat");
        }
        if (!Objects.equals(oldContext.getNearbyStructure(), newContext.getNearbyStructure())) {
            changedProps.add("nearbyStructure");
        }
        if (oldContext.isUnderground() != newContext.isUnderground()) {
            changedProps.add("underground");
        }
        if (!Objects.equals(oldContext.getCurrentActivity(), newContext.getCurrentActivity())) {
            changedProps.add("currentActivity");
        }
        if (!Objects.equals(oldContext.getHealthLevel(), newContext.getHealthLevel())) {
            changedProps.add("healthLevel");
        }
        if (oldContext.isNearBoss() != newContext.isNearBoss()) {
            changedProps.add("nearBoss");
        }

        return changedProps;
    }

    @Override
    public double calculateSimilarity(IGameContext context1, IGameContext context2) {
        if (context1 == null || context2 == null) {
            return 0.0;
        }

        int totalProperties = 0;
        int matchingProperties = 0;

        // Compare major properties with weights
        totalProperties += 3; // biome weight
        if (Objects.equals(context1.getBiomeCategory(), context2.getBiomeCategory())) {
            matchingProperties += 3;
        }

        totalProperties += 2; // dimension weight
        if (Objects.equals(context1.getDimension(), context2.getDimension())) {
            matchingProperties += 2;
        }

        totalProperties += 1; // time weight
        if (Objects.equals(context1.getTimeOfDay(), context2.getTimeOfDay())) {
            matchingProperties += 1;
        }

        totalProperties += 1; // weather weight
        if (Objects.equals(context1.getWeather(), context2.getWeather())) {
            matchingProperties += 1;
        }

        totalProperties += 2; // height weight
        if (Objects.equals(context1.getHeightBand(), context2.getHeightBand())) {
            matchingProperties += 2;
        }

        totalProperties += 2; // combat weight
        if (context1.isInCombat() == context2.isInCombat()) {
            matchingProperties += 2;
        }

        totalProperties += 1; // activity weight
        if (Objects.equals(context1.getCurrentActivity(), context2.getCurrentActivity())) {
            matchingProperties += 1;
        }

        return (double) matchingProperties / totalProperties;
    }

    @Override
    public ChangeMagnitude getChangeMagnitude(IGameContext oldContext, IGameContext newContext) {
        if (oldContext == null) {
            return ChangeMagnitude.MAJOR; // First context is major
        }

        Set<String> changedProps = getChangedProperties(oldContext, newContext);

        if (changedProps.isEmpty()) {
            return ChangeMagnitude.NONE;
        }

        // Check for critical changes
        if ((changedProps.contains("inCombat") && newContext.isInCombat())
                || (changedProps.contains("nearBoss") && newContext.isNearBoss())
                || (changedProps.contains("healthLevel")
                        && AsciiText.equalsIgnoreCase("critical", newContext.getHealthLevel()))) {
            return ChangeMagnitude.CRITICAL;
        }

        // Check for major changes
        if (changedProps.contains("dimension") || changedProps.contains("biomeCategory")) {
            return ChangeMagnitude.MAJOR;
        }

        // Check for moderate changes
        if (changedProps.contains("heightBand") || changedProps.contains("nearbyStructure")) {
            return ChangeMagnitude.MODERATE;
        }

        // Otherwise minor changes
        return ChangeMagnitude.MINOR;
    }

    /**
     * Compares a single property and adds it to the changes map if different.
     */
    private void compareProperty(String propertyName, Object oldValue, Object newValue,
            Map<String, PropertyChange> changes, Set<String> triggerProperties, boolean isTriggerProperty) {
        if (!Objects.equals(oldValue, newValue)) {
            IContextComparator.ChangeMagnitude magnitude = isTriggerProperty
                    ? IContextComparator.ChangeMagnitude.MODERATE
                    : IContextComparator.ChangeMagnitude.MINOR;

            PropertyChange change = new PropertyChange(
                    propertyName,
                    oldValue,
                    newValue,
                    magnitude,
                    isTriggerProperty);

            changes.put(propertyName, change);

            if (isTriggerProperty) {
                triggerProperties.add(propertyName);
            }
        }
    }

    /**
     * Calculates the overall magnitude of changes.
     */
    private ChangeMagnitude calculateMagnitude(Map<String, PropertyChange> propertyChanges,
            Set<String> triggerProperties) {
        if (propertyChanges.isEmpty()) {
            return ChangeMagnitude.NONE;
        }

        // Check for critical trigger properties
        if (triggerProperties.contains("inCombat")
                || triggerProperties.contains("nearBoss")
                || triggerProperties.contains("healthLevel")) {
            return ChangeMagnitude.CRITICAL;
        }

        // Check for major trigger properties
        if (triggerProperties.contains("dimension") || triggerProperties.contains("biomeCategory")) {
            return ChangeMagnitude.MAJOR;
        }

        // Check for moderate trigger properties
        if (triggerProperties.contains("heightBand") || triggerProperties.contains("nearbyStructure")) {
            return ChangeMagnitude.MODERATE;
        }

        // Otherwise minor
        return ChangeMagnitude.MINOR;
    }

    /**
     * Creates a comparison for the initial context (no previous context).
     */
    private ContextComparison createInitialContextComparison(IGameContext newContext) {
        Map<String, PropertyChange> propertyChanges = new HashMap<>();
        Set<String> triggerProperties = new HashSet<>();

        // Mark all major properties as "additions" for initial context
        addInitialProperty("biomeCategory", newContext.getBiomeCategory(), propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.BIOME_CATEGORY_IS_TRIGGER));
        addInitialProperty("dimension", newContext.getDimension(), propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.DIMENSION_IS_TRIGGER));
        addInitialProperty("timeOfDay", newContext.getTimeOfDay(), propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.TIME_OF_DAY_IS_TRIGGER));
        addInitialProperty("weather", newContext.getWeather(), propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.WEATHER_IS_TRIGGER));
        addInitialProperty("heightBand", newContext.getHeightBand(), propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.HEIGHT_BAND_IS_TRIGGER));
        addInitialProperty("inCombat", newContext.isInCombat(), propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.IN_COMBAT_IS_TRIGGER));
        addInitialProperty("nearbyStructure", newContext.getNearbyStructure(), propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.NEARBY_STRUCTURE_IS_TRIGGER));
        addInitialProperty("healthLevel", newContext.getHealthLevel(), propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.HEALTH_LEVEL_IS_TRIGGER));
        addInitialProperty("nearBoss", newContext.isNearBoss(), propertyChanges, triggerProperties,
                triggerFlag(MusicConfigDefaults.ContextComparison.NEAR_BOSS_IS_TRIGGER));

        return new ContextComparison(
                null,
                newContext,
                propertyChanges,
                ChangeMagnitude.MAJOR, // Initial context is always major
                1.0, // Perfect similarity to itself
                triggerProperties);
    }

    /**
     * Adds a property as an initial addition.
     */
    private void addInitialProperty(String propertyName, Object value,
            Map<String, PropertyChange> changes, Set<String> triggerProperties, boolean isTriggerProperty) {
        if (value != null) {
            IContextComparator.ChangeMagnitude magnitude = isTriggerProperty
                    ? IContextComparator.ChangeMagnitude.MAJOR
                    : IContextComparator.ChangeMagnitude.MINOR;

            PropertyChange change = new PropertyChange(
                    propertyName,
                    null,
                    value,
                    magnitude,
                    isTriggerProperty);

            changes.put(propertyName, change);

            if (isTriggerProperty) {
                triggerProperties.add(propertyName);
            }
        }
    }

    /**
     * Reads a trigger flag. A null result falls back to the path default so an
     * unstubbed configuration double does not fail the comparison.
     *
     * @param path trigger-property flag
     * @return true when the property is trigger-worthy
     */
    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static boolean isCriticalHealth(String healthLevel) {
        return healthLevel != null && AsciiText.equalsIgnoreCase("critical", healthLevel.trim());
    }

    private boolean triggerFlag(ConfigPath<Boolean> path) {
        Boolean value = configManager.getConfig(path);
        if (value == null) {
            return Boolean.TRUE.equals(path.getDefaultValue());
        }
        return value;
    }
}
