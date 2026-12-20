package com.kerkfleet.aimbientmusic.foundation.gamestate;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Metadata about a game state gatherer's capabilities and configuration.
 * 
 * This class provides introspection information about what a particular
 * game state gatherer can provide and how it operates.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class GameStateGathererMetadata {

    private final String name;
    private final String description;
    private final String version;
    private final Set<String> supportedProperties;
    private final boolean supportsCaching;
    private final long cacheDurationMs;
    private final boolean supportsAsync;
    private final int priority;

    private GameStateGathererMetadata(Builder builder) {
        this.name = builder.name;
        this.description = builder.description;
        this.version = builder.version;
        this.supportedProperties = Collections.unmodifiableSet(new HashSet<>(builder.supportedProperties));
        this.supportsCaching = builder.supportsCaching;
        this.cacheDurationMs = builder.cacheDurationMs;
        this.supportsAsync = builder.supportsAsync;
        this.priority = builder.priority;
    }

    /**
     * Gets the gatherer name.
     * 
     * @return gatherer name
     */
    public String getName() {
        return name;
    }

    /**
     * Gets the gatherer description.
     * 
     * @return gatherer description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Gets the gatherer version.
     * 
     * @return gatherer version
     */
    public String getVersion() {
        return version;
    }

    /**
     * Gets the set of supported state properties.
     * 
     * @return unmodifiable set of supported properties
     */
    public Set<String> getSupportedProperties() {
        return supportedProperties;
    }

    /**
     * Checks if the gatherer supports caching.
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
     * Checks if the gatherer supports async operations.
     * 
     * @return true if async operations are supported
     */
    public boolean supportsAsync() {
        return supportsAsync;
    }

    /**
     * Gets the gatherer priority (higher = more preferred).
     * 
     * @return priority value
     */
    public int getPriority() {
        return priority;
    }

    /**
     * Creates a new builder for game state gatherer metadata.
     * 
     * @return new builder instance
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder class for GameStateGathererMetadata.
     */
    public static class Builder {
        private String name = "Unknown";
        private String description = "";
        private String version = "1.0.0";
        private Set<String> supportedProperties = new HashSet<>();
        private boolean supportsCaching = true;
        private long cacheDurationMs = 1000;
        private boolean supportsAsync = false;
        private int priority = 0;

        /**
         * Sets the gatherer name.
         * 
         * @param name gatherer name
         * @return this builder
         */
        public Builder withName(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the gatherer description.
         * 
         * @param description gatherer description
         * @return this builder
         */
        public Builder withDescription(String description) {
            this.description = description;
            return this;
        }

        /**
         * Sets the gatherer version.
         * 
         * @param version gatherer version
         * @return this builder
         */
        public Builder withVersion(String version) {
            this.version = version;
            return this;
        }

        /**
         * Sets the supported properties.
         * 
         * @param supportedProperties set of supported properties
         * @return this builder
         */
        public Builder withSupportedProperties(Set<String> supportedProperties) {
            this.supportedProperties = new HashSet<>(supportedProperties);
            return this;
        }

        /**
         * Adds a supported property.
         * 
         * @param property property name
         * @return this builder
         */
        public Builder addSupportedProperty(String property) {
            this.supportedProperties.add(property);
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
         * Sets the gatherer priority.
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
         * @return new GameStateGathererMetadata instance
         */
        public GameStateGathererMetadata build() {
            return new GameStateGathererMetadata(this);
        }
    }

    @Override
    public String toString() {
        return "GameStateGathererMetadata{" +
                "name='" + name + '\'' +
                ", version='" + version + '\'' +
                ", supportedProperties=" + supportedProperties.size() +
                ", caching=" + supportsCaching +
                ", async=" + supportsAsync +
                ", priority=" + priority +
                '}';
    }
}
