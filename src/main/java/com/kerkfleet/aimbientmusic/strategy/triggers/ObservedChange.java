package com.kerkfleet.aimbientmusic.strategy.triggers;

import java.util.Objects;

/**
 * One filtered context-property change, without a processing-layer type.
 *
 * The trigger stage copies debounce results into this value so strategy
 * detectors do not depend on the processing layer.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ObservedChange {

    private final String propertyName;
    private final Object previousValue;
    private final Object currentValue;

    /**
     * Creates an observed change.
     *
     * @param propertyName  comparator property name
     * @param previousValue previous value, or null
     * @param currentValue  current value, or null
     */
    public ObservedChange(String propertyName, Object previousValue, Object currentValue) {
        this.propertyName = Objects.requireNonNull(propertyName, "propertyName cannot be null");
        this.previousValue = previousValue;
        this.currentValue = currentValue;
    }

    /**
     * @return property name
     */
    public String getPropertyName() {
        return propertyName;
    }

    /**
     * @return previous value, or null
     */
    public Object getPreviousValue() {
        return previousValue;
    }

    /**
     * @return current value, or null
     */
    public Object getCurrentValue() {
        return currentValue;
    }
}
