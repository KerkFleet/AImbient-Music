package com.kerkfleet.aimbientmusic.strategy.triggers;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.Objects;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.DetectedTrigger;
import com.kerkfleet.aimbientmusic.domain.models.ITrigger;

/**
 * Shared config lookup and trigger construction for one property detector.
 *
 * Subclasses decide only whether the old and new values are a firing
 * transition. Probability at or below zero, and NaN, keep the detector quiet.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public abstract class AbstractPropertyTriggerDetector implements ITriggerDetector {

    private final IConfigurationManager configManager;

    /**
     * Creates a detector that reads probability and preemption from config.
     *
     * @param configManager configuration manager
     */
    protected AbstractPropertyTriggerDetector(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
    }

    /**
     * @return probability configuration path
     */
    protected abstract ConfigPath<Double> probabilityPath();

    /**
     * @return preemption configuration path
     */
    protected abstract ConfigPath<Boolean> preemptivePath();

    /**
     * @param previousValue previous property value
     * @param currentValue  current property value
     * @return true when this transition should be considered
     */
    protected abstract boolean matches(Object previousValue, Object currentValue);

    @Override
    public Optional<ITrigger> detect(Object previousValue, Object currentValue) {
        if (!matches(previousValue, currentValue)) {
            return Optional.empty();
        }

        double probability = readProbability();
        if (Double.isNaN(probability) || probability <= 0.0d) {
            return Optional.empty();
        }

        boolean preemptive = readPreemptive();
        String description = getTriggerType().getConfigKey()
                + " (" + text(previousValue) + " -> " + text(currentValue) + ")";
        return Optional.of(new DetectedTrigger(
                getTriggerType(),
                probability,
                description,
                getPropertyName(),
                previousValue == null ? null : String.valueOf(previousValue),
                currentValue == null ? null : String.valueOf(currentValue),
                preemptive,
                getTriggerType().getDefaultPriority()));
    }

    /**
     * Reads probability. A null config result uses the path default.
     *
     * @return configured probability, or NaN when nothing usable is configured
     */
    protected double readProbability() {
        Double value = configManager.getConfig(probabilityPath());
        if (value == null) {
            value = probabilityPath().getDefaultValue();
        }
        return value == null ? Double.NaN : value;
    }

    /**
     * Reads the preemption flag. A null config result uses the path default.
     *
     * @return true when the trigger is preemptive
     */
    protected boolean readPreemptive() {
        Boolean value = configManager.getConfig(preemptivePath());
        if (value == null) {
            value = preemptivePath().getDefaultValue();
        }
        return Boolean.TRUE.equals(value);
    }

    /**
     * @param previous previous value
     * @param current  current value
     * @return true when the two values are not equal
     */
    protected static boolean valueChanged(Object previous, Object current) {
        return !Objects.equals(previous, current);
    }

    /**
     * @param value property value
     * @return true when the value is null or blank text
     */
    protected static boolean isBlank(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty();
    }

    /**
     * @param value property value
     * @return true when the value names the critical health band
     */
    protected static boolean isCritical(Object value) {
        return value != null && AsciiText.equalsIgnoreCase("critical", String.valueOf(value).trim());
    }

    private static String text(Object value) {
        return value == null ? "none" : String.valueOf(value);
    }
}
