package com.kerkfleet.aimbientmusic.processing.context;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Metadata about a context gatherer for introspection and configuration.
 * 
 * This class provides information about a context gatherer's capabilities,
 * performance characteristics, and configuration requirements.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ContextGathererMetadata {

    private final String name;
    private final String description;
    private final Set<String> supportedProperties;
    private final boolean supportsCaching;
    private final long cacheDurationMs;
    private final boolean supportsAsync;
    private final Map<String, String> configurationHints;

    private ContextGathererMetadata(Builder builder) {
        this.name = Objects.requireNonNull(builder.name, "name cannot be null");
        this.description = builder.description != null ? builder.description : "";
        this.supportedProperties = Collections.unmodifiableSet(new HashSet<>(builder.supportedProperties));
        this.supportsCaching = builder.supportsCaching;
        this.cacheDurationMs = builder.cacheDurationMs;
        this.supportsAsync = builder.supportsAsync;
        this.configurationHints = Collections.unmodifiableMap(new HashMap<>(builder.configurationHints));
    }

    /**
     * Gets the name of the context gatherer.
     * 
     * @return gatherer name
     */
    public String getName() {
        return name;
    }

    /**
     * Gets the description of the context gatherer.
     * 
     * @return gatherer description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Gets the set of context properties this gatherer can provide.
     * 
     * @return set of supported property names
     */
    public Set<String> getSupportedProperties() {
        return supportedProperties;
    }

    /**
     * Checks if the gatherer supports caching.
     * 
     * @return true if caching is supported, false otherwise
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
     * Checks if the gatherer supports asynchronous operation.
     * 
     * @return true if async operation is supported, false otherwise
     */
    public boolean supportsAsync() {
        return supportsAsync;
    }

    /**
     * Gets configuration hints for this gatherer.
     * 
     * @return map of configuration keys to their descriptions
     */
    public Map<String, String> getConfigurationHints() {
        return configurationHints;
    }

    /**
     * Creates a new builder for ContextGathererMetadata.
     * 
     * @return new builder instance
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for creating ContextGathererMetadata instances.
     */
    public static final class Builder {
        private String name;
        private String description;
        private final Set<String> supportedProperties = new HashSet<>();
        private boolean supportsCaching = true;
        private long cacheDurationMs = 1000;
        private boolean supportsAsync = false;
        private final Map<String, String> configurationHints = new HashMap<>();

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

        public Builder withSupportedProperty(String property) {
            this.supportedProperties.add(property);
            return this;
        }

        public Builder withSupportedProperties(String... properties) {
            Collections.addAll(this.supportedProperties, properties);
            return this;
        }

        public Builder withCachingSupport(boolean supportsCaching) {
            this.supportsCaching = supportsCaching;
            return this;
        }

        public Builder withCacheDuration(long cacheDurationMs) {
            this.cacheDurationMs = cacheDurationMs;
            return this;
        }

        public Builder withAsyncSupport(boolean supportsAsync) {
            this.supportsAsync = supportsAsync;
            return this;
        }

        public Builder withConfigurationHint(String key, String description) {
            this.configurationHints.put(key, description);
            return this;
        }

        public ContextGathererMetadata build() {
            if (name == null) {
                throw new IllegalStateException("name must be set");
            }
            return new ContextGathererMetadata(this);
        }
    }

    @Override
    public String toString() {
        return "ContextGathererMetadata{" +
                "name='" + name + '\'' +
                ", description='" + description + '\'' +
                ", supportedProperties=" + supportedProperties +
                ", supportsCaching=" + supportsCaching +
                ", cacheDurationMs=" + cacheDurationMs +
                ", supportsAsync=" + supportsAsync +
                ", configurationHints=" + configurationHints +
                '}';
    }
}