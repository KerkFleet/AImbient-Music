package com.kerkfleet.aimbientmusic.processing.pipeline;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Metadata about a pipeline stage for introspection and debugging.
 * 
 * This class provides information about a pipeline stage's characteristics,
 * dependencies, and configuration requirements. It's used for:
 * - Debugging and logging
 * - Pipeline validation
 * - Configuration validation
 * - Performance monitoring
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class PipelineStageMetadata {

    private final String name;
    private final String description;
    private final Set<String> requiredConfigPaths;
    private final Set<String> optionalConfigPaths;
    private final Set<String> publishedEventTypes;
    private final Set<String> consumedEventTypes;
    private final Map<String, String> algorithmMapping;
    private final boolean isAsync;
    private final int priority;

    private PipelineStageMetadata(Builder builder) {
        this.name = Objects.requireNonNull(builder.name, "name cannot be null");
        this.description = builder.description != null ? builder.description : "";
        this.requiredConfigPaths = Collections.unmodifiableSet(new HashSet<>(builder.requiredConfigPaths));
        this.optionalConfigPaths = Collections.unmodifiableSet(new HashSet<>(builder.optionalConfigPaths));
        this.publishedEventTypes = Collections.unmodifiableSet(new HashSet<>(builder.publishedEventTypes));
        this.consumedEventTypes = Collections.unmodifiableSet(new HashSet<>(builder.consumedEventTypes));
        this.algorithmMapping = Collections.unmodifiableMap(new HashMap<>(builder.algorithmMapping));
        this.isAsync = builder.isAsync;
        this.priority = builder.priority;
    }

    /**
     * Gets the stage name.
     * 
     * @return stage name
     */
    public String getName() {
        return name;
    }

    /**
     * Gets the stage description.
     * 
     * @return stage description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Gets the configuration paths required by this stage.
     * 
     * @return set of required configuration paths
     */
    public Set<String> getRequiredConfigPaths() {
        return requiredConfigPaths;
    }

    /**
     * Gets the optional configuration paths used by this stage.
     * 
     * @return set of optional configuration paths
     */
    public Set<String> getOptionalConfigPaths() {
        return optionalConfigPaths;
    }

    /**
     * Gets all configuration paths (required + optional) used by this stage.
     * 
     * @return set of all configuration paths
     */
    public Set<String> getAllConfigPaths() {
        Set<String> all = new HashSet<>(requiredConfigPaths);
        all.addAll(optionalConfigPaths);
        return all;
    }

    /**
     * Gets the event types published by this stage.
     * 
     * @return set of published event type names
     */
    public Set<String> getPublishedEventTypes() {
        return publishedEventTypes;
    }

    /**
     * Gets the event types consumed by this stage.
     * 
     * @return set of consumed event type names
     */
    public Set<String> getConsumedEventTypes() {
        return consumedEventTypes;
    }

    /**
     * Gets the algorithm mapping information for this stage.
     * 
     * This maps algorithm specification references to implementation details.
     * For example: "Algorithm.md Line 5" -> "Check cooldown timer completion"
     * 
     * @return map of algorithm references to descriptions
     */
    public Map<String, String> getAlgorithmMapping() {
        return algorithmMapping;
    }

    /**
     * Checks if this stage supports asynchronous execution.
     * 
     * @return true if async execution is supported, false otherwise
     */
    public boolean isAsync() {
        return isAsync;
    }

    /**
     * Gets the execution priority of this stage.
     * 
     * @return priority (lower numbers = higher priority)
     */
    public int getPriority() {
        return priority;
    }

    /**
     * Creates a new builder for PipelineStageMetadata.
     * 
     * @return new builder instance
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for creating PipelineStageMetadata instances.
     */
    public static final class Builder {
        private String name;
        private String description;
        private final Set<String> requiredConfigPaths = new HashSet<>();
        private final Set<String> optionalConfigPaths = new HashSet<>();
        private final Set<String> publishedEventTypes = new HashSet<>();
        private final Set<String> consumedEventTypes = new HashSet<>();
        private final Map<String, String> algorithmMapping = new HashMap<>();
        private boolean isAsync = false;
        private int priority = 100;

        private Builder() {
        }

        /**
         * Sets the stage name.
         * 
         * @param name stage name
         * @return this builder
         */
        public Builder withName(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the stage description.
         * 
         * @param description stage description
         * @return this builder
         */
        public Builder withDescription(String description) {
            this.description = description;
            return this;
        }

        /**
         * Adds a required configuration path.
         * 
         * @param configPath configuration path
         * @return this builder
         */
        public Builder withRequiredConfig(String configPath) {
            this.requiredConfigPaths.add(configPath);
            return this;
        }

        /**
         * Adds multiple required configuration paths.
         * 
         * @param configPaths configuration paths
         * @return this builder
         */
        public Builder withRequiredConfigs(String... configPaths) {
            Collections.addAll(this.requiredConfigPaths, configPaths);
            return this;
        }

        /**
         * Adds an optional configuration path.
         * 
         * @param configPath configuration path
         * @return this builder
         */
        public Builder withOptionalConfig(String configPath) {
            this.optionalConfigPaths.add(configPath);
            return this;
        }

        /**
         * Adds multiple optional configuration paths.
         * 
         * @param configPaths configuration paths
         * @return this builder
         */
        public Builder withOptionalConfigs(String... configPaths) {
            Collections.addAll(this.optionalConfigPaths, configPaths);
            return this;
        }

        /**
         * Adds a published event type.
         * 
         * @param eventType event type name
         * @return this builder
         */
        public Builder withPublishedEvent(String eventType) {
            this.publishedEventTypes.add(eventType);
            return this;
        }

        /**
         * Adds multiple published event types.
         * 
         * @param eventTypes event type names
         * @return this builder
         */
        public Builder withPublishedEvents(String... eventTypes) {
            Collections.addAll(this.publishedEventTypes, eventTypes);
            return this;
        }

        /**
         * Adds a consumed event type.
         * 
         * @param eventType event type name
         * @return this builder
         */
        public Builder withConsumedEvent(String eventType) {
            this.consumedEventTypes.add(eventType);
            return this;
        }

        /**
         * Adds multiple consumed event types.
         * 
         * @param eventTypes event type names
         * @return this builder
         */
        public Builder withConsumedEvents(String... eventTypes) {
            Collections.addAll(this.consumedEventTypes, eventTypes);
            return this;
        }

        /**
         * Adds an algorithm mapping.
         * 
         * @param algorithmRef   reference to algorithm specification
         * @param implementation description of implementation
         * @return this builder
         */
        public Builder withAlgorithmMapping(String algorithmRef, String implementation) {
            this.algorithmMapping.put(algorithmRef, implementation);
            return this;
        }

        /**
         * Sets whether this stage supports async execution.
         * 
         * @param isAsync true if async is supported
         * @return this builder
         */
        public Builder withAsyncSupport(boolean isAsync) {
            this.isAsync = isAsync;
            return this;
        }

        /**
         * Sets the execution priority.
         * 
         * @param priority execution priority (lower = higher priority)
         * @return this builder
         */
        public Builder withPriority(int priority) {
            this.priority = priority;
            return this;
        }

        /**
         * Builds the PipelineStageMetadata instance.
         * 
         * @return new PipelineStageMetadata instance
         * @throws IllegalStateException if name is not set
         */
        public PipelineStageMetadata build() {
            if (name == null) {
                throw new IllegalStateException("name must be set");
            }
            return new PipelineStageMetadata(this);
        }
    }

    @Override
    public String toString() {
        return "PipelineStageMetadata{" +
                "name='" + name + '\'' +
                ", description='" + description + '\'' +
                ", requiredConfigPaths=" + requiredConfigPaths +
                ", optionalConfigPaths=" + optionalConfigPaths +
                ", publishedEventTypes=" + publishedEventTypes +
                ", consumedEventTypes=" + consumedEventTypes +
                ", algorithmMapping=" + algorithmMapping +
                ", isAsync=" + isAsync +
                ", priority=" + priority +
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

        PipelineStageMetadata that = (PipelineStageMetadata) obj;
        return isAsync == that.isAsync &&
                priority == that.priority &&
                Objects.equals(name, that.name) &&
                Objects.equals(description, that.description) &&
                Objects.equals(requiredConfigPaths, that.requiredConfigPaths) &&
                Objects.equals(optionalConfigPaths, that.optionalConfigPaths) &&
                Objects.equals(publishedEventTypes, that.publishedEventTypes) &&
                Objects.equals(consumedEventTypes, that.consumedEventTypes) &&
                Objects.equals(algorithmMapping, that.algorithmMapping);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, description, requiredConfigPaths, optionalConfigPaths,
                publishedEventTypes, consumedEventTypes, algorithmMapping, isAsync, priority);
    }
}