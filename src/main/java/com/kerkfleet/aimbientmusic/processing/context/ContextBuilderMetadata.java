package com.kerkfleet.aimbientmusic.processing.context;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Metadata about a context builder's capabilities and configuration.
 * 
 * This class provides introspection information about what a particular
 * context builder can provide and how it operates.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ContextBuilderMetadata {

    private final String name;
    private final String description;
    private final String version;
    private final Set<String> requiredStrategies;
    private final Set<String> optionalStrategies;
    private final boolean supportsCaching;
    private final long cacheDurationMs;
    private final boolean supportsAsync;
    private final int priority;

    private ContextBuilderMetadata(Builder builder) {
        this.name = builder.name;
        this.description = builder.description;
        this.version = builder.version;
        this.requiredStrategies = Collections.unmodifiableSet(new HashSet<>(builder.requiredStrategies));
        this.optionalStrategies = Collections.unmodifiableSet(new HashSet<>(builder.optionalStrategies));
        this.supportsCaching = builder.supportsCaching;
        this.cacheDurationMs = builder.cacheDurationMs;
        this.supportsAsync = builder.supportsAsync;
        this.priority = builder.priority;
    }

    /**
     * Gets the builder name.
     * 
     * @return builder name
     */
    public String getName() {
        return name;
    }

    /**
     * Gets the builder description.
     * 
     * @return builder description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Gets the builder version.
     * 
     * @return builder version
     */
    public String getVersion() {
        return version;
    }

    /**
     * Gets the set of required interpretation strategies.
     * 
     * @return unmodifiable set of required strategies
     */
    public Set<String> getRequiredStrategies() {
        return requiredStrategies;
    }

    /**
     * Gets the set of optional interpretation strategies.
     * 
     * @return unmodifiable set of optional strategies
     */
    public Set<String> getOptionalStrategies() {
        return optionalStrategies;
    }

    /**
     * Checks if the builder supports caching.
     * 
     * @return true if caching is supported
     */
    public boolean supportsCaching() {
        return supportsCaching;
    }

    /**
     * Gets the cache duration in milliseconds.
     * 
     * @return cache duration in milliseconds
     */
    public long getCacheDurationMs() {
        return cacheDurationMs;
    }

    /**
     * Checks if the builder supports async operations.
     * 
     * @return true if async operations are supported
     */
    public boolean supportsAsync() {
        return supportsAsync;
    }

    /**
     * Gets the builder priority (higher = more preferred).
     * 
     * @return priority value
     */
    public int getPriority() {
        return priority;
    }

    /**
     * Creates a new builder for context builder metadata.
     * 
     * @return new builder instance
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder class for ContextBuilderMetadata.
     */
    public static class Builder {
        private String name = "Unknown";
        private String description = "";
        private String version = "1.0.0";
        private Set<String> requiredStrategies = new HashSet<>();
        private Set<String> optionalStrategies = new HashSet<>();
        private boolean supportsCaching = true;
        private long cacheDurationMs = 1000;
        private boolean supportsAsync = false;
        private int priority = 0;

        /**
         * Sets the builder name.
         * 
         * @param name builder name
         * @return this builder
         */
        public Builder withName(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the builder description.
         * 
         * @param description builder description
         * @return this builder
         */
        public Builder withDescription(String description) {
            this.description = description;
            return this;
        }

        /**
         * Sets the builder version.
         * 
         * @param version builder version
         * @return this builder
         */
        public Builder withVersion(String version) {
            this.version = version;
            return this;
        }

        /**
         * Sets the required strategies.
         * 
         * @param requiredStrategies set of required strategies
         * @return this builder
         */
        public Builder withRequiredStrategies(Set<String> requiredStrategies) {
            this.requiredStrategies = new HashSet<>(requiredStrategies);
            return this;
        }

        /**
         * Adds a required strategy.
         * 
         * @param strategy strategy name
         * @return this builder
         */
        public Builder addRequiredStrategy(String strategy) {
            this.requiredStrategies.add(strategy);
            return this;
        }

        /**
         * Sets the optional strategies.
         * 
         * @param optionalStrategies set of optional strategies
         * @return this builder
         */
        public Builder withOptionalStrategies(Set<String> optionalStrategies) {
            this.optionalStrategies = new HashSet<>(optionalStrategies);
            return this;
        }

        /**
         * Adds an optional strategy.
         * 
         * @param strategy strategy name
         * @return this builder
         */
        public Builder addOptionalStrategy(String strategy) {
            this.optionalStrategies.add(strategy);
            return this;
        }

        /**
         * Sets whether caching is supported.
         * 
         * @param supportsCaching true if caching is supported
         * @return this builder
         */
        public Builder withSupportsCaching(boolean supportsCaching) {
            this.supportsCaching = supportsCaching;
            return this;
        }

        /**
         * Sets the cache duration.
         * 
         * @param cacheDurationMs cache duration in milliseconds
         * @return this builder
         */
        public Builder withCacheDurationMs(long cacheDurationMs) {
            this.cacheDurationMs = cacheDurationMs;
            return this;
        }

        /**
         * Sets whether async operations are supported.
         * 
         * @param supportsAsync true if async operations are supported
         * @return this builder
         */
        public Builder withSupportsAsync(boolean supportsAsync) {
            this.supportsAsync = supportsAsync;
            return this;
        }

        /**
         * Sets the builder priority.
         * 
         * @param priority priority value (higher = more preferred)
         * @return this builder
         */
        public Builder withPriority(int priority) {
            this.priority = priority;
            return this;
        }

        /**
         * Builds the metadata instance.
         * 
         * @return new ContextBuilderMetadata instance
         */
        public ContextBuilderMetadata build() {
            return new ContextBuilderMetadata(this);
        }
    }

    @Override
    public String toString() {
        return "ContextBuilderMetadata{" +
                "name='" + name + '\'' +
                ", version='" + version + '\'' +
                ", requiredStrategies=" + requiredStrategies.size() +
                ", optionalStrategies=" + optionalStrategies.size() +
                ", caching=" + supportsCaching +
                ", async=" + supportsAsync +
                ", priority=" + priority +
                '}';
    }
}
