package com.kerkfleet.aimbientmusic.configuration;

/**
 * Central configuration manager for the AImbient Music system.
 * 
 * This interface provides type-safe access to configuration values,
 * supports hot-reloading, and publishes events when configuration changes.
 * Part of the Configuration Layer in the 5-layer architecture.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IConfigurationManager {

    /**
     * Gets a configuration value using a type-safe path.
     * 
     * @param <T>  the type of the configuration value
     * @param path the configuration path with type information
     * @return the configuration value, or default if not found/invalid
     * @throws ConfigurationException if configuration cannot be accessed
     */
    <T> T getConfig(ConfigPath<T> path);

    /**
     * Updates a configuration value and publishes change events.
     * 
     * @param <T>   the type of the configuration value
     * @param path  the configuration path to update
     * @param value the new value to set
     * @throws ConfigurationException if value is invalid or update fails
     */
    <T> void updateConfig(ConfigPath<T> path, T value);

    /**
     * Checks if a configuration path exists and has a value.
     * 
     * @param path the configuration path to check
     * @return true if path exists and has a value, false otherwise
     */
    boolean hasConfig(ConfigPath<?> path);

    /**
     * Gets a configuration section for hierarchical access.
     * 
     * @param sectionPath the path to the configuration section
     * @return configuration section instance
     * @throws ConfigurationException if section cannot be accessed
     */
    ConfigurationSection getSection(String sectionPath);

    /**
     * Reloads configuration from the source (hot-reload).
     * Publishes configuration change events for modified values.
     * 
     * @throws ConfigurationException if reload fails
     */
    void reload();

    /**
     * Validates the current configuration against the schema.
     * 
     * @return true if configuration is valid, false otherwise
     */
    boolean validateConfiguration();

    /**
     * Gets the configuration source being used.
     * 
     * @return the configuration source
     */
    ConfigurationSource getSource();

    /**
     * Enables or disables configuration change events.
     * Useful for preventing event spam during bulk updates.
     * 
     * @param enabled true to enable events, false to disable
     */
    void setEventsEnabled(boolean enabled);

    /**
     * Checks if configuration change events are currently enabled.
     * 
     * @return true if events are enabled, false otherwise
     */
    boolean areEventsEnabled();
}
