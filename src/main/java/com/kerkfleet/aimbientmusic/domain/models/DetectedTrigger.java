package com.kerkfleet.aimbientmusic.domain.models;

import java.util.Objects;

/**
 * Concrete trigger produced by the novel trigger detectors.
 *
 * Preemption overrides {@link ITrigger#isPreemptive()}. Selection priority
 * comes from {@link TriggerType#getDefaultPriority()}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class DetectedTrigger implements ITrigger {

    private final TriggerType type;
    private final double strength;
    private final double probability;
    private final String description;
    private final String changedProperty;
    private final String previousValue;
    private final String currentValue;
    private final long timestamp;
    private final boolean preemptive;
    private final int priority;

    /**
     * Creates a detected trigger.
     *
     * @param type             trigger type
     * @param probability      configured playback probability
     * @param description      human-readable cause
     * @param changedProperty  context property that changed
     * @param previousValue    previous property text, or null
     * @param currentValue     current property text, or null
     * @param preemptive       whether this trigger may interrupt cooldown
     * @param priority         selection priority (higher wins)
     */
    public DetectedTrigger(
            TriggerType type,
            double probability,
            String description,
            String changedProperty,
            String previousValue,
            String currentValue,
            boolean preemptive,
            int priority) {
        this.type = Objects.requireNonNull(type, "type cannot be null");
        this.changedProperty = Objects.requireNonNull(changedProperty, "changedProperty cannot be null");
        if (priority < 0) {
            throw new IllegalArgumentException("priority cannot be negative");
        }
        this.strength = 1.0d;
        this.probability = probability;
        this.description = description == null ? "" : description;
        this.previousValue = previousValue;
        this.currentValue = currentValue;
        this.timestamp = System.currentTimeMillis();
        this.preemptive = preemptive;
        this.priority = priority;
    }

    @Override
    public TriggerType getType() {
        return type;
    }

    @Override
    public double getStrength() {
        return strength;
    }

    @Override
    public double getProbability() {
        return probability;
    }

    @Override
    public String getDescription() {
        return description;
    }

    @Override
    public String getChangedProperty() {
        return changedProperty;
    }

    @Override
    public String getPreviousValue() {
        return previousValue;
    }

    @Override
    public String getCurrentValue() {
        return currentValue;
    }

    @Override
    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public boolean shouldStopCurrentMusic() {
        return preemptive;
    }

    @Override
    public boolean shouldStartNewMusic() {
        return true;
    }

    @Override
    public int getPriority() {
        return priority;
    }

    @Override
    public boolean isPreemptive() {
        return preemptive;
    }

    @Override
    public String toString() {
        return "DetectedTrigger{type=" + type
                + ", probability=" + probability
                + ", preemptive=" + preemptive
                + ", priority=" + priority
                + ", property=" + changedProperty
                + ", change=" + previousValue + " -> " + currentValue
                + "}";
    }
}
