package com.kerkfleet.aimbientmusic.strategy.validation;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Basic implementation of context validation strategy.
 * 
 * This strategy implements comprehensive context validation with configurable
 * rules for data completeness, integrity, and freshness. It provides both
 * strict and lenient validation modes based on configuration.
 * 
 * Validation checks include:
 * - Required field presence validation
 * - Numeric range validation (light level, height, etc.)
 * - Context freshness validation
 * - Data consistency validation
 * 
 * Configuration paths used:
 * - strategies.context_validation.strict_mode
 * - strategies.context_validation.max_context_age_seconds
 * - strategies.context_validation.required_fields
 * - strategies.context_validation.optional_fields
 * - strategies.context_validation.min_light_level
 * - strategies.context_validation.max_light_level
 * - strategies.context_validation.min_height
 * - strategies.context_validation.max_height
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class BasicContextValidationStrategy implements IContextValidationStrategy {

    private static final Logger LOGGER = LogManager.getLogger(BasicContextValidationStrategy.class);

    // Valid height bands for O(1) lookup performance
    private static final Set<String> VALID_HEIGHT_BANDS = Set.of(
            "bedrock", "deepslate", "stone", "surface", "mountains", "sky", "unknown");

    // Dependencies
    private final IConfigurationManager configManager;

    /**
     * Creates a new BasicContextValidationStrategy.
     * 
     * @param configManager configuration manager for accessing validation settings
     */
    public BasicContextValidationStrategy(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
    }

    @Override
    public ContextValidationResult validate(IGameContext context) {
        if (context == null) {
            throw new IllegalArgumentException("context cannot be null");
        }

        long startTime = System.currentTimeMillis();
        LOGGER.debug("Validating context: {}", context);

        try {
            List<String> errors = new ArrayList<>();
            List<String> warnings = new ArrayList<>();

            // 1. Validate context freshness
            validateContextAge(context, errors, warnings);

            // 2. Validate required fields
            validateRequiredFields(context, errors, warnings);

            // 3. Validate numeric ranges
            validateNumericRanges(context, errors, warnings);

            // 4. Validate optional fields (warnings only)
            validateOptionalFields(context, warnings);

            // 5. Validate data consistency
            validateDataConsistency(context, errors, warnings);

            long validationTime = System.currentTimeMillis() - startTime;

            // Determine result based on errors and configuration
            if (!errors.isEmpty()) {
                String summary = String.format("Validation failed with %d errors and %d warnings",
                        errors.size(), warnings.size());
                LOGGER.debug("Context validation failed: {}", summary);
                return ContextValidationResult.failure(errors, warnings, summary, validationTime);
            } else if (!warnings.isEmpty()) {
                String summary = String.format("Validation succeeded with %d warnings", warnings.size());
                LOGGER.debug("Context validation succeeded with warnings: {}", summary);
                return ContextValidationResult.successWithWarnings(warnings, summary, validationTime);
            } else {
                String summary = "Context validation passed all checks";
                LOGGER.debug("Context validation successful");
                return ContextValidationResult.success(summary, validationTime);
            }

        } catch (Exception e) {
            long validationTime = System.currentTimeMillis() - startTime;
            LOGGER.error("Error during context validation: {}", e.getMessage(), e);

            List<String> errors = List.of("Validation failed due to internal error: " + e.getMessage());
            return ContextValidationResult.failure(errors, "Validation error", validationTime);
        }
    }

    private void validateContextAge(IGameContext context, List<String> errors, List<String> warnings) {
        long currentTime = System.currentTimeMillis();
        long contextTime = context.getTimestamp();
        long ageSeconds = (currentTime - contextTime) / 1000;

        int maxAge = configManager.getConfig(MusicConfigDefaults.ContextValidation.MAX_CONTEXT_AGE_SECONDS);

        if (ageSeconds > maxAge) {
            String message = String.format("Context is stale: %d seconds old (max: %d)", ageSeconds, maxAge);

            boolean strictMode = configManager.getConfig(MusicConfigDefaults.ContextValidation.STRICT_MODE);
            if (strictMode) {
                errors.add(message);
            } else {
                warnings.add(message);
            }
        }
    }

    private void validateRequiredFields(IGameContext context, List<String> errors, List<String> warnings) {
        List<String> requiredFields = configManager.getConfig(MusicConfigDefaults.ContextValidation.REQUIRED_FIELDS);
        boolean strictMode = configManager.getConfig(MusicConfigDefaults.ContextValidation.STRICT_MODE);
        boolean allowIncomplete = configManager
                .getConfig(MusicConfigDefaults.ContextValidation.ALLOW_INCOMPLETE_WITH_WARNINGS);

        for (String field : requiredFields) {
            boolean isValid = validateField(context, field);

            if (!isValid) {
                String message = "Required field '" + field + "' is missing or invalid";

                if (strictMode || !allowIncomplete) {
                    errors.add(message);
                } else {
                    warnings.add(message);
                }
            }
        }
    }

    private void validateOptionalFields(IGameContext context, List<String> warnings) {
        List<String> optionalFields = configManager.getConfig(MusicConfigDefaults.ContextValidation.OPTIONAL_FIELDS);

        for (String field : optionalFields) {
            boolean isValid = validateField(context, field);

            if (!isValid) {
                warnings.add("Optional field '" + field + "' is missing (recommended for optimal music selection)");
            }
        }
    }

    private boolean validateField(IGameContext context, String fieldName) {
        switch (fieldName) {
            case "biomeCategory":
                return context.getBiomeCategory() != null;
            case "dimension":
                return context.getDimension() != null && !context.getDimension().trim().isEmpty();
            case "timeOfDay":
                return context.getTimeOfDay() != null && !context.getTimeOfDay().trim().isEmpty();
            case "weather":
                return context.getWeather() != null && !context.getWeather().trim().isEmpty();
            case "currentActivity":
                return context.getCurrentActivity() != null && !context.getCurrentActivity().trim().isEmpty();
            case "nearbyStructure":
                // Nearby structure can be null (no structure nearby), so we only check for
                // empty string
                return context.getNearbyStructure() == null || !context.getNearbyStructure().trim().isEmpty();
            case "equipment":
                return context.getEquipment() != null && !context.getEquipment().trim().isEmpty();
            case "healthLevel":
                return context.getHealthLevel() != null && !context.getHealthLevel().trim().isEmpty();
            default:
                LOGGER.warn("Unknown field '{}' in validation configuration", fieldName);
                return true; // Unknown fields are considered valid to avoid breaking validation
        }
    }

    private void validateNumericRanges(IGameContext context, List<String> errors, List<String> warnings) {
        // Validate light level range (0-15)
        int lightLevel = context.getLightLevel();
        int minLight = configManager.getConfig(MusicConfigDefaults.ContextValidation.MIN_LIGHT_LEVEL);
        int maxLight = configManager.getConfig(MusicConfigDefaults.ContextValidation.MAX_LIGHT_LEVEL);

        if (lightLevel < minLight || lightLevel > maxLight) {
            errors.add(String.format("Light level %d is out of valid range [%d, %d]",
                    lightLevel, minLight, maxLight));
        }

        // Validate height band - must be a valid height band string
        String heightBand = context.getHeightBand();
        if (!VALID_HEIGHT_BANDS.contains(heightBand)) {
            errors.add(String.format("Height band '%s' is not a valid height band. Must be one of: %s",
                    heightBand, String.join(", ", VALID_HEIGHT_BANDS)));
        }

        // Validate mob count (non-negative)
        int mobCount = context.getNearbyMobCount();
        if (mobCount < 0) {
            errors.add("Nearby mob count cannot be negative: " + mobCount);
        }
    }

    private void validateDataConsistency(IGameContext context, List<String> errors, List<String> warnings) {
        // Check for logical inconsistencies

        // If underground, light level should typically be lower
        if (context.isUnderground() && context.getLightLevel() > 10) {
            warnings.add("High light level while underground may indicate inconsistent data");
        }

        // If in combat, there should be nearby mobs (unless boss fight)
        if (context.isInCombat() && context.getNearbyMobCount() == 0 && !context.isNearBoss()) {
            warnings.add("In combat but no nearby mobs detected - may indicate stale data");
        }

        // If near boss, combat should typically be active
        if (context.isNearBoss() && !context.isInCombat()) {
            warnings.add("Near boss but not in combat - unusual situation");
        }

        // Validate dimension consistency with other data
        String dimension = context.getDimension();
        if (dimension != null) {
            if (AsciiText.equalsIgnoreCase("nether", dimension) && context.getWeather() != null) {
                warnings.add("Weather data present in Nether dimension (should be null)");
            }

            if (AsciiText.equalsIgnoreCase("end", dimension) && context.getTimeOfDay() != null &&
                    !AsciiText.equalsIgnoreCase("always_night", context.getTimeOfDay())) {
                warnings.add("Time of day data may be inconsistent in End dimension");
            }
        }
    }

    @Override
    public StrategyConfiguration getConfiguration() {
        return StrategyConfiguration.builder()
                .withName("BasicContextValidation")
                .withDescription("Validates game context for completeness, integrity, and consistency")
                .withConfigurationSection("strategies.context_validation")
                .withRequiredSettings(
                        "strict_mode", "timeout_ms", "max_context_age_seconds",
                        "required_fields", "min_light_level", "max_light_level",
                        "min_height", "max_height")
                .withOptionalSettings(
                        "allow_incomplete_with_warnings", "optional_fields")
                .withVersion("1.0.0")
                .withThreadSafe(true)
                .build();
    }
}
