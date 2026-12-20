package com.kerkfleet.aimbientmusic.foundation.events;

import java.util.Objects;

/**
 * Event published when a configuration value changes.
 * 
 * This event is part of the Foundation Layer and enables loose coupling
 * between the configuration system and other components that need to
 * react to configuration changes.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ConfigurationChangedEvent extends MusicEvent {

    private final String configurationPath;
    private final Object oldValue;
    private final Object newValue;
    private final String changeReason;

    /**
     * Creates a new ConfigurationChangedEvent.
     * 
     * @param configurationPath the configuration path that changed
     * @param oldValue          the previous value (may be null)
     * @param newValue          the new value (may be null)
     */
    public ConfigurationChangedEvent(String configurationPath, Object oldValue, Object newValue) {
        this(configurationPath, oldValue, newValue, null);
    }

    /**
     * Creates a new ConfigurationChangedEvent with a reason.
     * 
     * @param configurationPath the configuration path that changed
     * @param oldValue          the previous value (may be null)
     * @param newValue          the new value (may be null)
     * @param changeReason      the reason for the change (e.g., "user edit", "hot
     *                          reload")
     */
    public ConfigurationChangedEvent(String configurationPath, Object oldValue, Object newValue, String changeReason) {
        super();
        this.configurationPath = Objects.requireNonNull(configurationPath, "configurationPath cannot be null");
        this.oldValue = oldValue;
        this.newValue = newValue;
        this.changeReason = changeReason;
    }

    /**
     * Gets the configuration path that changed.
     * 
     * @return the configuration path
     */
    public String getConfigurationPath() {
        return configurationPath;
    }

    /**
     * Gets the previous value before the change.
     * 
     * @return the old value, or null if there was no previous value
     */
    public Object getOldValue() {
        return oldValue;
    }

    /**
     * Gets the new value after the change.
     * 
     * @return the new value, or null if the configuration was removed
     */
    public Object getNewValue() {
        return newValue;
    }

    /**
     * Gets the reason for the configuration change.
     * 
     * @return the change reason, or null if not specified
     */
    public String getChangeReason() {
        return changeReason;
    }

    /**
     * Checks if this represents a configuration value being added.
     * 
     * @return true if old value was null and new value is not null
     */
    public boolean isAddition() {
        return oldValue == null && newValue != null;
    }

    /**
     * Checks if this represents a configuration value being removed.
     * 
     * @return true if old value was not null and new value is null
     */
    public boolean isRemoval() {
        return oldValue != null && newValue == null;
    }

    /**
     * Checks if this represents a configuration value being modified.
     * 
     * @return true if both old and new values are not null and different
     */
    public boolean isModification() {
        return oldValue != null && newValue != null && !Objects.equals(oldValue, newValue);
    }

    /**
     * Gets the type of change that occurred.
     * 
     * @return the change type as a string
     */
    public String getChangeType() {
        if (isAddition()) {
            return "ADDITION";
        } else if (isRemoval()) {
            return "REMOVAL";
        } else if (isModification()) {
            return "MODIFICATION";
        } else {
            return "NO_CHANGE";
        }
    }

    /**
     * Checks if this configuration change affects a specific path or its children.
     * 
     * @param pathPrefix the path prefix to check
     * @return true if this change affects the specified path or its children
     */
    public boolean affectsPath(String pathPrefix) {
        if (pathPrefix == null) {
            return false;
        }
        if (pathPrefix.isEmpty()) {
            return true; // Empty string matches all paths
        }
        return configurationPath.equals(pathPrefix) || configurationPath.startsWith(pathPrefix + ".");
    }

    @Override
    public String toString() {
        return "ConfigurationChangedEvent{" +
                "path='" + configurationPath + '\'' +
                ", oldValue=" + oldValue +
                ", newValue=" + newValue +
                ", changeType=" + getChangeType() +
                (changeReason != null ? ", reason='" + changeReason + '\'' : "") +
                ", timestamp=" + getTimestamp() +
                ", eventId=" + getEventId() +
                '}';
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null || getClass() != obj.getClass()) {
            return false;
        }
        ConfigurationChangedEvent that = (ConfigurationChangedEvent) obj;
        return Objects.equals(configurationPath, that.configurationPath) &&
                Objects.equals(oldValue, that.oldValue) &&
                Objects.equals(newValue, that.newValue) &&
                Objects.equals(changeReason, that.changeReason) &&
                Objects.equals(getEventId(), that.getEventId());
    }

    @Override
    public int hashCode() {
        return Objects.hash(configurationPath, oldValue, newValue, changeReason, getEventId());
    }
}
