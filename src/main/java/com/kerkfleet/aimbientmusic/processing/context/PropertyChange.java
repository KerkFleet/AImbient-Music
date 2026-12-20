package com.kerkfleet.aimbientmusic.processing.context;

import java.util.Objects;
import java.util.Optional;

/**
 * Represents a change in a specific context property.
 * 
 * This class captures detailed information about how a single property
 * changed between two game contexts, including the old and new values,
 * the magnitude of the change, and metadata about the change.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class PropertyChange {

    private final String propertyName;
    private final Object oldValue;
    private final Object newValue;
    private final IContextComparator.ChangeMagnitude magnitude;
    private final boolean isTriggerWorthy;
    private final String description;

    /**
     * Creates a new PropertyChange.
     * 
     * @param propertyName    the name of the property that changed
     * @param oldValue        the previous value (can be null)
     * @param newValue        the current value (can be null)
     * @param magnitude       the magnitude of this change
     * @param isTriggerWorthy whether this change might trigger music
     * @param description     optional description of the change
     */
    public PropertyChange(
            String propertyName,
            Object oldValue,
            Object newValue,
            IContextComparator.ChangeMagnitude magnitude,
            boolean isTriggerWorthy,
            String description) {

        this.propertyName = Objects.requireNonNull(propertyName, "propertyName cannot be null");
        this.oldValue = oldValue;
        this.newValue = newValue;
        this.magnitude = Objects.requireNonNull(magnitude, "magnitude cannot be null");
        this.isTriggerWorthy = isTriggerWorthy;
        this.description = description;
    }

    /**
     * Creates a new PropertyChange with default description.
     * 
     * @param propertyName    the name of the property that changed
     * @param oldValue        the previous value (can be null)
     * @param newValue        the current value (can be null)
     * @param magnitude       the magnitude of this change
     * @param isTriggerWorthy whether this change might trigger music
     */
    public PropertyChange(
            String propertyName,
            Object oldValue,
            Object newValue,
            IContextComparator.ChangeMagnitude magnitude,
            boolean isTriggerWorthy) {

        this(propertyName, oldValue, newValue, magnitude, isTriggerWorthy,
                generateDefaultDescription(propertyName, oldValue, newValue));
    }

    /**
     * Gets the name of the property that changed.
     * 
     * @return property name
     */
    public String getPropertyName() {
        return propertyName;
    }

    /**
     * Gets the previous value of the property.
     * 
     * @return Optional containing the old value, or empty if there was no previous
     *         value
     */
    public Optional<Object> getOldValue() {
        return Optional.ofNullable(oldValue);
    }

    /**
     * Gets the current value of the property.
     * 
     * @return Optional containing the new value, or empty if the property was
     *         removed
     */
    public Optional<Object> getNewValue() {
        return Optional.ofNullable(newValue);
    }

    /**
     * Gets the magnitude of this change.
     * 
     * @return change magnitude (NONE, MINOR, MODERATE, MAJOR, CRITICAL)
     */
    public IContextComparator.ChangeMagnitude getMagnitude() {
        return magnitude;
    }

    /**
     * Checks if this change is significant enough to potentially trigger music.
     * 
     * @return true if this change might trigger music, false otherwise
     */
    public boolean isTriggerWorthy() {
        return isTriggerWorthy;
    }

    /**
     * Gets a description of this change.
     * 
     * @return Optional containing the description, or empty if no description was
     *         provided
     */
    public Optional<String> getDescription() {
        return Optional.ofNullable(description);
    }

    /**
     * Checks if this represents a property addition (old value was null, new value
     * is not null).
     * 
     * @return true if this is a property addition, false otherwise
     */
    public boolean isAddition() {
        return oldValue == null && newValue != null;
    }

    /**
     * Checks if this represents a property removal (old value was not null, new
     * value is null).
     * 
     * @return true if this is a property removal, false otherwise
     */
    public boolean isRemoval() {
        return oldValue != null && newValue == null;
    }

    /**
     * Checks if this represents a property modification (both old and new values
     * are not null).
     * 
     * @return true if this is a property modification, false otherwise
     */
    public boolean isModification() {
        return oldValue != null && newValue != null;
    }

    /**
     * Gets the type of change this represents.
     * 
     * @return change type (ADDITION, REMOVAL, MODIFICATION)
     */
    public ChangeType getChangeType() {
        if (isAddition()) {
            return ChangeType.ADDITION;
        } else if (isRemoval()) {
            return ChangeType.REMOVAL;
        } else {
            return ChangeType.MODIFICATION;
        }
    }

    /**
     * Gets a human-readable summary of this change.
     * 
     * @return formatted summary string
     */
    public String getSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append(propertyName).append(": ");

        switch (getChangeType()) {
            case ADDITION:
                sb.append("added (").append(newValue).append(")");
                break;
            case REMOVAL:
                sb.append("removed (was ").append(oldValue).append(")");
                break;
            case MODIFICATION:
                sb.append(oldValue).append(" -> ").append(newValue);
                break;
        }

        sb.append(" [").append(magnitude).append("]");

        if (isTriggerWorthy) {
            sb.append(" *trigger*");
        }

        return sb.toString();
    }

    /**
     * Generates a default description for a property change.
     */
    private static String generateDefaultDescription(String propertyName, Object oldValue, Object newValue) {
        if (oldValue == null && newValue != null) {
            return propertyName + " added: " + newValue;
        } else if (oldValue != null && newValue == null) {
            return propertyName + " removed: " + oldValue;
        } else if (oldValue != null && newValue != null) {
            return propertyName + " changed: " + oldValue + " -> " + newValue;
        } else {
            return propertyName + " change detected";
        }
    }

    /**
     * Enumeration of property change types.
     */
    public enum ChangeType {
        /** Property was added (old value was null, new value is not null) */
        ADDITION,

        /** Property was removed (old value was not null, new value is null) */
        REMOVAL,

        /** Property was modified (both old and new values are not null) */
        MODIFICATION
    }

    @Override
    public String toString() {
        return "PropertyChange{" +
                "propertyName='" + propertyName + '\'' +
                ", oldValue=" + oldValue +
                ", newValue=" + newValue +
                ", magnitude=" + magnitude +
                ", isTriggerWorthy=" + isTriggerWorthy +
                ", description='" + description + '\'' +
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

        PropertyChange that = (PropertyChange) obj;
        return isTriggerWorthy == that.isTriggerWorthy &&
                Objects.equals(propertyName, that.propertyName) &&
                Objects.equals(oldValue, that.oldValue) &&
                Objects.equals(newValue, that.newValue) &&
                magnitude == that.magnitude &&
                Objects.equals(description, that.description);
    }

    @Override
    public int hashCode() {
        return Objects.hash(propertyName, oldValue, newValue, magnitude, isTriggerWorthy, description);
    }
}