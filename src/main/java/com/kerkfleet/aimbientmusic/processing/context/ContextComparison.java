package com.kerkfleet.aimbientmusic.processing.context;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Represents the result of comparing two game contexts.
 * 
 * This class contains detailed information about what changed between
 * two contexts, including specific property changes, change magnitudes,
 * and metadata useful for trigger detection and music selection.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ContextComparison {

    private final IGameContext oldContext;
    private final IGameContext newContext;
    private final Map<String, PropertyChange> propertyChanges;
    private final IContextComparator.ChangeMagnitude overallMagnitude;
    private final double similarityScore;
    private final long comparisonTimestamp;
    private final Set<String> triggerProperties;

    /**
     * Creates a new ContextComparison.
     * 
     * @param oldContext        the previous context (can be null)
     * @param newContext        the current context
     * @param propertyChanges   map of property names to their changes
     * @param overallMagnitude  the overall change magnitude
     * @param similarityScore   similarity score between 0.0 and 1.0
     * @param triggerProperties set of properties that might trigger music
     */
    public ContextComparison(
            IGameContext oldContext,
            IGameContext newContext,
            Map<String, PropertyChange> propertyChanges,
            IContextComparator.ChangeMagnitude overallMagnitude,
            double similarityScore,
            Set<String> triggerProperties) {

        this.oldContext = oldContext;
        this.newContext = Objects.requireNonNull(newContext, "newContext cannot be null");
        this.propertyChanges = Collections.unmodifiableMap(new HashMap<>(propertyChanges));
        this.overallMagnitude = Objects.requireNonNull(overallMagnitude, "overallMagnitude cannot be null");
        this.similarityScore = Math.max(0.0, Math.min(1.0, similarityScore)); // Clamp to [0.0, 1.0]
        this.comparisonTimestamp = System.currentTimeMillis();
        this.triggerProperties = Collections.unmodifiableSet(new HashSet<>(triggerProperties));
    }

    /**
     * Gets the previous context that was compared.
     * 
     * @return Optional containing the old context, or empty if this was an initial
     *         comparison
     */
    public Optional<IGameContext> getOldContext() {
        return Optional.ofNullable(oldContext);
    }

    /**
     * Gets the current context that was compared.
     * 
     * @return the new context
     */
    public IGameContext getNewContext() {
        return newContext;
    }

    /**
     * Gets all property changes detected in this comparison.
     * 
     * @return map of property names to their change details
     */
    public Map<String, PropertyChange> getPropertyChanges() {
        return propertyChanges;
    }

    /**
     * Gets the change details for a specific property.
     * 
     * @param propertyName the name of the property to check
     * @return Optional containing the property change, or empty if property didn't
     *         change
     */
    public Optional<PropertyChange> getPropertyChange(String propertyName) {
        return Optional.ofNullable(propertyChanges.get(propertyName));
    }

    /**
     * Gets the overall magnitude of changes between the contexts.
     * 
     * @return change magnitude (NONE, MINOR, MODERATE, MAJOR, CRITICAL)
     */
    public IContextComparator.ChangeMagnitude getOverallMagnitude() {
        return overallMagnitude;
    }

    /**
     * Gets the similarity score between the contexts.
     * 
     * @return similarity score between 0.0 (completely different) and 1.0
     *         (identical)
     */
    public double getSimilarityScore() {
        return similarityScore;
    }

    /**
     * Gets the timestamp when this comparison was performed.
     * 
     * @return timestamp in milliseconds since epoch
     */
    public long getComparisonTimestamp() {
        return comparisonTimestamp;
    }

    /**
     * Gets the properties that might trigger music based on their changes.
     * 
     * @return set of property names that could trigger music
     */
    public Set<String> getTriggerProperties() {
        return triggerProperties;
    }

    /**
     * Gets the names of all properties that changed.
     * 
     * @return set of property names that have changes
     */
    public Set<String> getChangedPropertyNames() {
        return propertyChanges.keySet();
    }

    /**
     * Checks if any properties changed between the contexts.
     * 
     * @return true if any changes detected, false otherwise
     */
    public boolean hasChanges() {
        return !propertyChanges.isEmpty();
    }

    /**
     * Checks if there are changes that might trigger music.
     * 
     * @return true if trigger-worthy changes detected, false otherwise
     */
    public boolean hasTriggerChanges() {
        return !triggerProperties.isEmpty();
    }

    /**
     * Checks if a specific property changed.
     * 
     * @param propertyName the property name to check
     * @return true if the property changed, false otherwise
     */
    public boolean hasPropertyChanged(String propertyName) {
        return propertyChanges.containsKey(propertyName);
    }

    /**
     * Gets changes of a specific magnitude or higher.
     * 
     * @param minimumMagnitude the minimum change magnitude to include
     * @return map of property names to changes that meet the magnitude threshold
     */
    public Map<String, PropertyChange> getChangesByMagnitude(IContextComparator.ChangeMagnitude minimumMagnitude) {
        return propertyChanges.entrySet().stream()
                .filter(entry -> entry.getValue().getMagnitude().ordinal() >= minimumMagnitude.ordinal())
                .collect(HashMap::new, (map, entry) -> map.put(entry.getKey(), entry.getValue()), HashMap::putAll);
    }

    /**
     * Gets a human-readable summary of this comparison.
     * 
     * @return formatted summary string
     */
    public String getSummary() {
        if (!hasChanges()) {
            return "No changes detected";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Changes: ").append(propertyChanges.size()).append(" properties");
        sb.append(", Magnitude: ").append(overallMagnitude);
        sb.append(", Similarity: ").append(String.format("%.2f", similarityScore));

        if (hasTriggerChanges()) {
            sb.append(", Triggers: ").append(triggerProperties.size());
        }

        return sb.toString();
    }

    @Override
    public String toString() {
        return "ContextComparison{" +
                "propertyChanges=" + propertyChanges.size() +
                ", overallMagnitude=" + overallMagnitude +
                ", similarityScore=" + similarityScore +
                ", triggerProperties=" + triggerProperties.size() +
                ", timestamp=" + comparisonTimestamp +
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

        ContextComparison that = (ContextComparison) obj;
        return Double.compare(that.similarityScore, similarityScore) == 0 &&
                comparisonTimestamp == that.comparisonTimestamp &&
                Objects.equals(oldContext, that.oldContext) &&
                Objects.equals(newContext, that.newContext) &&
                Objects.equals(propertyChanges, that.propertyChanges) &&
                overallMagnitude == that.overallMagnitude &&
                Objects.equals(triggerProperties, that.triggerProperties);
    }

    @Override
    public int hashCode() {
        return Objects.hash(oldContext, newContext, propertyChanges, overallMagnitude,
                similarityScore, comparisonTimestamp, triggerProperties);
    }
}