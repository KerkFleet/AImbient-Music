<!-- 243e21c4-31d1-4be5-946a-859c1c37daa7 02982530-cc6d-4a2f-b9d8-dd1584323cb4 -->
# Make Property Trigger-Worthiness Configuration-Driven

## Problem

Currently, which context properties are "trigger-worthy" (can trigger music playback) is hardcoded in `BasicContextComparator.java`:

- **Trigger properties** (hardcoded `true`): biomeCategory, dimension, heightBand, inCombat, nearbyStructure  
- **Non-trigger properties** (hardcoded `false`): timeOfDay, weather, underground, currentActivity

This prevents users from customizing trigger sensitivity without modifying code.

## Solution

Add configuration entries to control trigger-worthiness for each property, following the existing architecture patterns.

## Implementation Steps

### 1. Add Configuration Entries

**File**: `src/main/java/com/kerkfleet/aimbientmusic/configuration/MusicConfigDefaults.java`

Add a new nested class `ContextComparison` in the `MusicConfigDefaults` class with ConfigPath entries for each property's trigger-worthiness:

```java
public static final class ContextComparison {
    public static final ConfigPath<Boolean> BIOME_CATEGORY_IS_TRIGGER = ConfigPath.of(
        "music_system.algorithm.context_comparison.trigger_properties.biome_category",
        Boolean.class, true,
        "Whether biome category changes are trigger-worthy");
    
    public static final ConfigPath<Boolean> DIMENSION_IS_TRIGGER = ConfigPath.of(
        "music_system.algorithm.context_comparison.trigger_properties.dimension",
        Boolean.class, true,
        "Whether dimension changes are trigger-worthy");
    
    public static final ConfigPath<Boolean> HEIGHT_BAND_IS_TRIGGER = ConfigPath.of(
        "music_system.algorithm.context_comparison.trigger_properties.height_band",
        Boolean.class, true,
        "Whether height band changes are trigger-worthy");
    
    public static final ConfigPath<Boolean> IN_COMBAT_IS_TRIGGER = ConfigPath.of(
        "music_system.algorithm.context_comparison.trigger_properties.in_combat",
        Boolean.class, true,
        "Whether combat state changes are trigger-worthy");
    
    public static final ConfigPath<Boolean> NEARBY_STRUCTURE_IS_TRIGGER = ConfigPath.of(
        "music_system.algorithm.context_comparison.trigger_properties.nearby_structure",
        Boolean.class, true,
        "Whether structure proximity changes are trigger-worthy");
    
    public static final ConfigPath<Boolean> TIME_OF_DAY_IS_TRIGGER = ConfigPath.of(
        "music_system.algorithm.context_comparison.trigger_properties.time_of_day",
        Boolean.class, false,
        "Whether time of day changes are trigger-worthy");
    
    public static final ConfigPath<Boolean> WEATHER_IS_TRIGGER = ConfigPath.of(
        "music_system.algorithm.context_comparison.trigger_properties.weather",
        Boolean.class, false,
        "Whether weather changes are trigger-worthy");
    
    public static final ConfigPath<Boolean> UNDERGROUND_IS_TRIGGER = ConfigPath.of(
        "music_system.algorithm.context_comparison.trigger_properties.underground",
        Boolean.class, false,
        "Whether underground status changes are trigger-worthy");
    
    public static final ConfigPath<Boolean> CURRENT_ACTIVITY_IS_TRIGGER = ConfigPath.of(
        "music_system.algorithm.context_comparison.trigger_properties.current_activity",
        Boolean.class, false,
        "Whether activity changes are trigger-worthy");
}
```

### 2. Add YAML Configuration Section

**File**: `src/main/resources/music-config-defaults.yml`

After the `context` section (around line 87), add:

```yaml
    # Context comparison configuration
    context_comparison:
      # Which property changes are considered "trigger-worthy"
      # Trigger-worthy changes can initiate the music algorithm pipeline
      trigger_properties:
        biome_category: true      # Major biome changes (e.g., Forest → Desert)
        dimension: true            # Dimension changes (Overworld → Nether)
        height_band: true          # Significant height changes
        in_combat: true            # Entering/exiting combat
        nearby_structure: true     # Discovering structures
        time_of_day: false         # Day/night transitions
        weather: false             # Weather changes
        underground: false         # Going underground/surfacing  
        current_activity: false    # Activity changes (building, mining, etc.)
```

### 3. Refactor BasicContextComparator to Accept Configuration

**File**: `src/main/java/com/kerkfleet/aimbientmusic/processing/context/BasicContextComparator.java`

Modify the class to:

1. Accept `IConfigurationManager` via constructor
2. Store configuration manager as field
3. Replace hardcoded boolean values with config lookups

**Changes**:

- Add constructor: `public BasicContextComparator(IConfigurationManager configManager)`
- Add field: `private final IConfigurationManager configManager;`
- Modify `compare()` method to use: `configManager.getConfig(MusicConfigDefaults.ContextComparison.BIOME_CATEGORY_IS_TRIGGER)` instead of hardcoded `true`/`false`
- Apply same pattern to all 9 `compareProperty()` calls (lines 37-54)
- Modify `createInitialContextComparison()` method similarly (lines 264-271)

### 4. Update Instantiation in MusicSystemManager

**File**: `src/main/java/com/kerkfleet/aimbientmusic/MusicSystemManager.java`

Change line 257 from:

```java
IContextComparator contextComparator = new BasicContextComparator();
```

To:

```java
IContextComparator contextComparator = new BasicContextComparator(configManager);
```

### 5. Update Tests

**File**: `src/test/java/com/kerkfleet/aimbientmusic/processing/context/BasicContextComparatorTest.java`

Update all test instantiations to pass a mock/test `IConfigurationManager`:

- Create a test configuration manager or mock
- Update all `new BasicContextComparator()` calls to `new BasicContextComparator(configManager)`
- Verify that trigger-worthiness is now determined by configuration

## Key Benefits

- Users can customize trigger sensitivity via YAML without code changes
- Follows existing architecture patterns (e.g., `BasicContextValidationStrategy`)
- Maintains backward compatibility via default values
- Enables hot-reloading of trigger configuration
- Allows experimental users to enable triggers like `weather` or `time_of_day`

## Testing Checklist

- Verify all 9 properties read from configuration correctly
- Test with default configuration (matches current hardcoded behavior)
- Test with custom configuration (e.g., enable weather triggers)
- Ensure `ContextComparison.getTriggerProperties()` returns correct set based on config
- Verify hot-reload works for trigger property changes

### To-dos

- [ ] Add ContextComparison configuration paths to MusicConfigDefaults.java
- [ ] Add context_comparison.trigger_properties section to music-config-defaults.yml
- [ ] Refactor BasicContextComparator to accept IConfigurationManager and read trigger settings from config
- [ ] Update BasicContextComparator instantiation in MusicSystemManager to pass configManager
- [ ] Update BasicContextComparatorTest to provide configuration manager to constructor