package com.kerkfleet.aimbientmusic.processing.context;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Metadata about a context comparator for introspection and configuration.
 * 
 * This class provides information about a context comparator's capabilities,
 * comparison algorithms, and configuration requirements.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ContextComparatorMetadata {

    private final String name;
    private final String description;
    private final Set<String> comparedProperties;
    private final Map<String, Double> propertyWeights;
    private final Map<String, String> algorithmDescriptions;

    private ContextComparatorMetadata(Builder builder) {
        this.name = Objects.requireNonNull(builder.name, "name cannot be null");
        this.description = builder.description != null ? builder.description : "";
        this.comparedProperties = Collections.unmodifiableSet(new HashSet<>(builder.comparedProperties));
        this.propertyWeights = Collections.unmodifiableMap(new HashMap<>(builder.propertyWeights));
        this.algorithmDescriptions = Collections.unmodifiableMap(new HashMap<>(builder.algorithmDescriptions));
    }

    /**
     * Gets the name of the context comparator.
     * 
     * @return comparator name
     */
    public String getName() {
        return name;
    }

    /**
     * Gets the description of the context comparator.
     * 
     * @return comparator description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Gets the set of properties this comparator analyzes.
     * 
     * @return set of compared property names
     */
    public Set<String> getComparedProperties() {
        return comparedProperties;
    }

    /**
     * Gets the weights assigned to different properties in similarity calculations.
     * 
     * @return map of property names to their weights
     */
    public Map<String, Double> getPropertyWeights() {
        return propertyWeights;
    }

    /**
     * Gets descriptions of the algorithms used for different types of comparisons.
     * 
     * @return map of algorithm names to their descriptions
     */
    public Map<String, String> getAlgorithmDescriptions() {
        return algorithmDescriptions;
    }

    /**
     * Creates a new builder for ContextComparatorMetadata.
     * 
     * @return new builder instance
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for creating ContextComparatorMetadata instances.
     */
    public static final class Builder {
        private String name;
        private String description;
        private final Set<String> comparedProperties = new HashSet<>();
        private final Map<String, Double> propertyWeights = new HashMap<>();
        private final Map<String, String> algorithmDescriptions = new HashMap<>();

        private Builder() {
        }

        public Builder withName(String name) {
            this.name = name;
            return this;
        }

        public Builder withDescription(String description) {
            this.description = description;
            return this;
        }

        public Builder withComparedProperty(String property) {
            this.comparedProperties.add(property);
            return this;
        }

        public Builder withComparedProperties(String... properties) {
            Collections.addAll(this.comparedProperties, properties);
            return this;
        }

        public Builder withPropertyWeight(String property, double weight) {
            this.propertyWeights.put(property, weight);
            return this;
        }

        public Builder withAlgorithmDescription(String algorithm, String description) {
            this.algorithmDescriptions.put(algorithm, description);
            return this;
        }

        public ContextComparatorMetadata build() {
            if (name == null) {
                throw new IllegalStateException("name must be set");
            }
            return new ContextComparatorMetadata(this);
        }
    }

    @Override
    public String toString() {
        return "ContextComparatorMetadata{" +
                "name='" + name + '\'' +
                ", description='" + description + '\'' +
                ", comparedProperties=" + comparedProperties +
                ", propertyWeights=" + propertyWeights +
                ", algorithmDescriptions=" + algorithmDescriptions +
                '}';
    }
}