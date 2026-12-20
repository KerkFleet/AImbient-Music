package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Interface representing a detected trigger for music playback.
 * 
 * A trigger represents a significant change in game context that
 * might warrant starting, stopping, or changing music.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface ITrigger {

    /**
     * Gets the type of this trigger.
     * 
     * @return the trigger type
     */
    TriggerType getType();

    /**
     * Gets the strength/confidence of this trigger.
     * 
     * @return trigger strength between 0.0 (weak) and 1.0 (strong)
     */
    double getStrength();

    /**
     * Gets the base probability for music playback with this trigger.
     * 
     * @return probability between 0.0 (never) and 1.0 (always)
     */
    double getProbability();

    /**
     * Gets a description of what caused this trigger.
     * 
     * @return human-readable trigger description
     */
    String getDescription();

    /**
     * Gets the context property that changed to cause this trigger.
     * 
     * @return the property name (e.g., "biome", "weather", "combat")
     */
    String getChangedProperty();

    /**
     * Gets the previous value of the changed property.
     * 
     * @return the old value, or null if this is the first context
     */
    String getPreviousValue();

    /**
     * Gets the current value of the changed property.
     * 
     * @return the new value
     */
    String getCurrentValue();

    /**
     * Gets the timestamp when this trigger was detected.
     * 
     * @return timestamp in milliseconds
     */
    long getTimestamp();

    /**
     * Checks if this trigger should stop current music.
     * 
     * @return true if current music should be stopped
     */
    boolean shouldStopCurrentMusic();

    /**
     * Checks if this trigger should start new music.
     * 
     * @return true if new music should be considered
     */
    boolean shouldStartNewMusic();

    /**
     * Checks whether this trigger may proceed while a cooldown is still running.
     * 
     * The default is not preemptive. Implementations that represent combat, boss,
     * dimension, or critical health set this from configuration.
     * 
     * @return true if the trigger may interrupt cooldown
     */
    default boolean isPreemptive() {
        return false;
    }

    /**
     * Gets the priority of this trigger relative to others.
     * Higher priority triggers take precedence.
     * 
     * @return trigger priority (higher = more important)
     */
    int getPriority();
}
