package com.kerkfleet.aimbientmusic.configuration;

import java.util.Objects;

/**
 * Type-safe configuration path for accessing configuration values.
 * 
 * This class provides compile-time type safety for configuration access
 * and helps prevent configuration key typos and type mismatches.
 * Part of the Configuration Layer in the 5-layer architecture.
 * 
 * @param <T> the type of value this path points to
 * @author KerkFleet
 * @since 1.0.0
 */
public class ConfigPath<T> {

    private final String path;
    private final Class<T> type;
    private final T defaultValue;
    private final String description;

    /**
     * Creates a new ConfigPath.
     * 
     * @param path         the dot-separated configuration path (e.g.,
     *                     "audio.volume.master")
     * @param type         the expected type of the configuration value
     * @param defaultValue the default value to use if not configured
     * @param description  human-readable description of this configuration
     */
    private ConfigPath(String path, Class<T> type, T defaultValue, String description) {
        this.path = Objects.requireNonNull(path, "path cannot be null");
        this.type = Objects.requireNonNull(type, "type cannot be null");
        this.defaultValue = defaultValue;
        this.description = description;
    }

    /**
     * Creates a configuration path with a default value.
     * 
     * @param <T>          the type of the configuration value
     * @param path         the dot-separated configuration path
     * @param type         the expected type of the configuration value
     * @param defaultValue the default value to use if not configured
     * @return new ConfigPath instance
     */
    public static <T> ConfigPath<T> of(String path, Class<T> type, T defaultValue) {
        return new ConfigPath<>(path, type, defaultValue, null);
    }

    /**
     * Creates a configuration path with a default value and description.
     * 
     * @param <T>          the type of the configuration value
     * @param path         the dot-separated configuration path
     * @param type         the expected type of the configuration value
     * @param defaultValue the default value to use if not configured
     * @param description  human-readable description of this configuration
     * @return new ConfigPath instance
     */
    public static <T> ConfigPath<T> of(String path, Class<T> type, T defaultValue, String description) {
        return new ConfigPath<>(path, type, defaultValue, description);
    }

    /**
     * Creates a configuration path without a default value.
     * 
     * @param <T>  the type of the configuration value
     * @param path the dot-separated configuration path
     * @param type the expected type of the configuration value
     * @return new ConfigPath instance
     */
    public static <T> ConfigPath<T> of(String path, Class<T> type) {
        return new ConfigPath<>(path, type, null, null);
    }

    /**
     * Gets the configuration path string.
     * 
     * @return the dot-separated path
     */
    public String getPath() {
        return path;
    }

    /**
     * Gets the expected type of the configuration value.
     * 
     * @return the value type
     */
    public Class<T> getType() {
        return type;
    }

    /**
     * Gets the default value for this configuration.
     * 
     * @return the default value, or null if none specified
     */
    public T getDefaultValue() {
        return defaultValue;
    }

    /**
     * Checks if this configuration path has a default value.
     * 
     * @return true if a default value is specified, false otherwise
     */
    public boolean hasDefaultValue() {
        return defaultValue != null;
    }

    /**
     * Gets the human-readable description of this configuration.
     * 
     * @return the description, or null if none specified
     */
    public String getDescription() {
        return description;
    }

    /**
     * Checks if this configuration path has a description.
     * 
     * @return true if a description is specified, false otherwise
     */
    public boolean hasDescription() {
        return description != null && !description.trim().isEmpty();
    }

    /**
     * Creates a sub-path relative to this path.
     * 
     * @param <U>        the type of the sub-path value
     * @param subPath    the sub-path to append
     * @param subType    the type of the sub-path value
     * @param subDefault the default value for the sub-path
     * @return new ConfigPath for the sub-path
     */
    public <U> ConfigPath<U> subPath(String subPath, Class<U> subType, U subDefault) {
        String fullPath = this.path + "." + subPath;
        return ConfigPath.of(fullPath, subType, subDefault);
    }

    /**
     * Creates a sub-path relative to this path without a default value.
     * 
     * @param <U>     the type of the sub-path value
     * @param subPath the sub-path to append
     * @param subType the type of the sub-path value
     * @return new ConfigPath for the sub-path
     */
    public <U> ConfigPath<U> subPath(String subPath, Class<U> subType) {
        String fullPath = this.path + "." + subPath;
        return ConfigPath.of(fullPath, subType);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null || getClass() != obj.getClass()) {
            return false;
        }
        ConfigPath<?> that = (ConfigPath<?>) obj;
        return Objects.equals(path, that.path) && Objects.equals(type, that.type);
    }

    @Override
    public int hashCode() {
        return Objects.hash(path, type);
    }

    @Override
    public String toString() {
        return "ConfigPath{" +
                "path='" + path + '\'' +
                ", type=" + type.getSimpleName() +
                ", hasDefault=" + hasDefaultValue() +
                '}';
    }
}
