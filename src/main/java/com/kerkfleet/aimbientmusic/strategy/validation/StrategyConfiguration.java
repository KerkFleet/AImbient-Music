package com.kerkfleet.aimbientmusic.strategy.validation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Configuration metadata for strategy implementations.
 * 
 * This class provides introspection information about strategy implementations,
 * including their configuration requirements, capabilities, and metadata.
 * Used for documentation, validation, and runtime configuration management.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class StrategyConfiguration {

    private final String name;
    private final String description;
    private final String configurationSection;
    private final List<String> requiredSettings;
    private final List<String> optionalSettings;
    private final String version;
    private final boolean threadSafe;

    /**
     * Private constructor - use builder.
     */
    private StrategyConfiguration(String name, String description, String configurationSection,
            List<String> requiredSettings, List<String> optionalSettings,
            String version, boolean threadSafe) {
        this.name = Objects.requireNonNull(name, "name cannot be null");
        this.description = description;
        this.configurationSection = configurationSection;
        this.requiredSettings = Collections.unmodifiableList(new ArrayList<>(requiredSettings));
        this.optionalSettings = Collections.unmodifiableList(new ArrayList<>(optionalSettings));
        this.version = version;
        this.threadSafe = threadSafe;
    }

    /**
     * Creates an empty strategy configuration.
     * 
     * @return empty configuration
     */
    public static StrategyConfiguration empty() {
        return new StrategyConfiguration("Unknown", "No description", null,
                Collections.emptyList(), Collections.emptyList(),
                "1.0.0", true);
    }

    /**
     * Creates a new builder for strategy configuration.
     * 
     * @return configuration builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Gets the strategy name.
     * 
     * @return strategy name
     */
    public String getName() {
        return name;
    }

    /**
     * Gets the strategy description.
     * 
     * @return strategy description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Gets the configuration section path.
     * 
     * @return configuration section path
     */
    public String getConfigurationSection() {
        return configurationSection;
    }

    /**
     * Gets the list of required configuration settings.
     * 
     * @return immutable list of required setting names
     */
    public List<String> getRequiredSettings() {
        return requiredSettings;
    }

    /**
     * Gets the list of optional configuration settings.
     * 
     * @return immutable list of optional setting names
     */
    public List<String> getOptionalSettings() {
        return optionalSettings;
    }

    /**
     * Gets the strategy version.
     * 
     * @return strategy version
     */
    public String getVersion() {
        return version;
    }

    /**
     * Checks if the strategy is thread-safe.
     * 
     * @return true if thread-safe, false otherwise
     */
    public boolean isThreadSafe() {
        return threadSafe;
    }

    /**
     * Checks if the strategy has a specific capability.
     * 
     * @param capability the capability to check for
     * @return true if the strategy has the capability, false otherwise
     */
    public boolean hasCapability(String capability) {
        if (capability == null) {
            return false;
        }

        // Check if capability is in required or optional settings
        return requiredSettings.contains(capability) || optionalSettings.contains(capability);
    }

    @Override
    public String toString() {
        return "StrategyConfiguration{" +
                "name='" + name + '\'' +
                ", description='" + description + '\'' +
                ", configurationSection='" + configurationSection + '\'' +
                ", requiredSettings=" + requiredSettings.size() +
                ", optionalSettings=" + optionalSettings.size() +
                ", version='" + version + '\'' +
                ", threadSafe=" + threadSafe +
                '}';
    }

    /**
     * Builder for StrategyConfiguration.
     */
    public static class Builder {
        private String name = "Unknown";
        private String description = "No description";
        private String configurationSection;
        private List<String> requiredSettings = new ArrayList<>();
        private List<String> optionalSettings = new ArrayList<>();
        private String version = "1.0.0";
        private boolean threadSafe = true;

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

        public Builder withConfigurationSection(String configurationSection) {
            this.configurationSection = configurationSection;
            return this;
        }

        public Builder withRequiredSettings(String... settings) {
            Collections.addAll(this.requiredSettings, settings);
            return this;
        }

        public Builder withOptionalSettings(String... settings) {
            Collections.addAll(this.optionalSettings, settings);
            return this;
        }

        public Builder withVersion(String version) {
            this.version = version;
            return this;
        }

        public Builder withThreadSafe(boolean threadSafe) {
            this.threadSafe = threadSafe;
            return this;
        }

        public StrategyConfiguration build() {
            return new StrategyConfiguration(name, description, configurationSection,
                    requiredSettings, optionalSettings, version, threadSafe);
        }
    }
}
