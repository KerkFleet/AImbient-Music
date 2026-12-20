package com.kerkfleet.aimbientmusic.configuration;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Represents a hierarchical section of configuration.
 * 
 * This class provides convenient access to related configuration values
 * that are grouped under a common path prefix. It allows working with
 * configuration sections as cohesive units.
 * Part of the Configuration Layer in the 5-layer architecture.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface ConfigurationSection {

    /**
     * Gets the base path of this configuration section.
     * 
     * @return the section path (e.g., "audio.volume")
     */
    String getSectionPath();

    /**
     * Gets a configuration value within this section.
     * 
     * @param <T>  the type of the configuration value
     * @param key  the key within this section (without the section prefix)
     * @param type the expected type of the value
     * @return the configuration value, or null if not found
     */
    <T> T getValue(String key, Class<T> type);

    /**
     * Gets a configuration value with a default.
     * 
     * @param <T>          the type of the configuration value
     * @param key          the key within this section
     * @param type         the expected type of the value
     * @param defaultValue the default value if not found
     * @return the configuration value, or default if not found
     */
    <T> T getValue(String key, Class<T> type, T defaultValue);

    /**
     * Sets a configuration value within this section.
     * 
     * @param <T>   the type of the configuration value
     * @param key   the key within this section
     * @param value the value to set
     */
    <T> void setValue(String key, T value);

    /**
     * Checks if a key exists within this section.
     * 
     * @param key the key to check
     * @return true if key exists, false otherwise
     */
    boolean hasKey(String key);

    /**
     * Gets all keys available in this section.
     * 
     * @return set of all keys in this section
     */
    Set<String> getKeys();

    /**
     * Gets all keys at a specific depth level.
     * Depth 0 returns direct children, depth 1 returns grandchildren, etc.
     * 
     * @param deep if true, returns all nested keys; if false, only direct children
     * @return set of keys at the specified depth
     */
    Set<String> getKeys(boolean deep);

    /**
     * Gets a nested configuration section.
     * 
     * @param key the key of the nested section
     * @return the nested configuration section
     */
    ConfigurationSection getSection(String key);

    /**
     * Creates a new nested section under this section.
     * 
     * @param key the key for the new section
     * @return the newly created configuration section
     */
    ConfigurationSection createSection(String key);

    /**
     * Gets all values in this section as a map.
     * 
     * @return map of all key-value pairs in this section
     */
    Map<String, Object> getValues();

    /**
     * Gets all values in this section as a map with specific depth.
     * 
     * @param deep if true, includes all nested values; if false, only direct values
     * @return map of key-value pairs
     */
    Map<String, Object> getValues(boolean deep);

    /**
     * Gets a string value from this section.
     * 
     * @param key the key to get
     * @return the string value, or null if not found or not a string
     */
    String getString(String key);

    /**
     * Gets a string value with a default.
     * 
     * @param key          the key to get
     * @param defaultValue the default value if not found
     * @return the string value, or default if not found
     */
    String getString(String key, String defaultValue);

    /**
     * Gets an integer value from this section.
     * 
     * @param key the key to get
     * @return the integer value, or 0 if not found or not an integer
     */
    int getInt(String key);

    /**
     * Gets an integer value with a default.
     * 
     * @param key          the key to get
     * @param defaultValue the default value if not found
     * @return the integer value, or default if not found
     */
    int getInt(String key, int defaultValue);

    /**
     * Gets a double value from this section.
     * 
     * @param key the key to get
     * @return the double value, or 0.0 if not found or not a double
     */
    double getDouble(String key);

    /**
     * Gets a double value with a default.
     * 
     * @param key          the key to get
     * @param defaultValue the default value if not found
     * @return the double value, or default if not found
     */
    double getDouble(String key, double defaultValue);

    /**
     * Gets a boolean value from this section.
     * 
     * @param key the key to get
     * @return the boolean value, or false if not found or not a boolean
     */
    boolean getBoolean(String key);

    /**
     * Gets a boolean value with a default.
     * 
     * @param key          the key to get
     * @param defaultValue the default value if not found
     * @return the boolean value, or default if not found
     */
    boolean getBoolean(String key, boolean defaultValue);

    /**
     * Gets a list value from this section.
     * 
     * @param key the key to get
     * @return the list value, or empty list if not found or not a list
     */
    List<Object> getList(String key);

    /**
     * Gets a list value with a default.
     * 
     * @param key          the key to get
     * @param defaultValue the default value if not found
     * @return the list value, or default if not found
     */
    List<Object> getList(String key, List<Object> defaultValue);

    /**
     * Gets a typed list value from this section.
     * 
     * @param <T>         the type of list elements
     * @param key         the key to get
     * @param elementType the expected type of list elements
     * @return the typed list value, or empty list if not found
     */
    <T> List<T> getList(String key, Class<T> elementType);

    /**
     * Removes a key from this section.
     * 
     * @param key the key to remove
     * @return the previous value, or null if key didn't exist
     */
    Object remove(String key);

    /**
     * Checks if this section is empty (has no keys).
     * 
     * @return true if section is empty, false otherwise
     */
    boolean isEmpty();

    /**
     * Gets the number of direct keys in this section.
     * 
     * @return the number of keys
     */
    int size();

    /**
     * Clears all values from this section.
     */
    void clear();
}
