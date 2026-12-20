package com.kerkfleet.aimbientmusic.configuration;

import java.util.Set;

/**
 * Abstract source for configuration data.
 * 
 * This interface abstracts where configuration data comes from (YAML files,
 * databases, remote sources, etc.) and provides a consistent API for
 * configuration managers to access values.
 * Part of the Configuration Layer in the 5-layer architecture.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface ConfigurationSource {

    /**
     * Gets a configuration value from the source.
     * 
     * @param <T>  the type of the configuration value
     * @param path the configuration path
     * @return the configuration value, or null if not found
     * @throws ConfigurationException if the source cannot be accessed
     */
    <T> T getValue(ConfigPath<T> path);

    /**
     * Sets a configuration value in the source.
     * 
     * @param <T>   the type of the configuration value
     * @param path  the configuration path
     * @param value the value to set
     * @throws ConfigurationException if the value cannot be set
     */
    <T> void setValue(ConfigPath<T> path, T value);

    /**
     * Gets the default value for a configuration path.
     * This typically comes from a defaults file or built-in defaults.
     * 
     * @param <T>  the type of the configuration value
     * @param path the configuration path
     * @return the default value, or null if no default exists
     */
    <T> T getDefaultValue(ConfigPath<T> path);

    /**
     * Checks if a configuration path exists in the source.
     * 
     * @param path the configuration path to check
     * @return true if the path exists, false otherwise
     */
    boolean hasPath(ConfigPath<?> path);

    /**
     * Gets all available configuration paths from the source.
     * 
     * @return set of all configuration paths
     */
    Set<String> getAllPaths();

    /**
     * Gets all configuration paths under a specific section.
     * 
     * @param sectionPath the section path (e.g., "audio.volume")
     * @return set of paths under the section
     */
    Set<String> getPathsInSection(String sectionPath);

    /**
     * Reloads configuration data from the underlying source.
     * This should be called when the source file/data has changed.
     * 
     * @throws ConfigurationException if reload fails
     */
    void reload();

    /**
     * Saves any pending changes back to the underlying source.
     * For file-based sources, this would write to disk.
     * 
     * @throws ConfigurationException if save fails
     */
    void save();

    /**
     * Checks if the configuration source is currently available.
     * 
     * @return true if source is available, false otherwise
     */
    boolean isAvailable();

    /**
     * Gets the last modification time of the source.
     * Used for detecting external changes for hot-reloading.
     * 
     * @return timestamp of last modification, or -1 if unknown
     */
    long getLastModified();

    /**
     * Gets a human-readable description of this configuration source.
     * 
     * @return source description (e.g., "YAML file: /path/to/config.yml")
     */
    String getSourceDescription();

    /**
     * Validates that the configuration source is properly formatted.
     * 
     * @return true if source is valid, false otherwise
     */
    boolean validate();

    /**
     * Creates a backup of the current configuration.
     * Useful before making significant changes.
     * 
     * @param backupName name/identifier for the backup
     * @throws ConfigurationException if backup creation fails
     */
    void createBackup(String backupName);

    /**
     * Restores configuration from a previously created backup.
     * 
     * @param backupName name/identifier of the backup to restore
     * @throws ConfigurationException if backup restore fails
     */
    void restoreBackup(String backupName);
}
