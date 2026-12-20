package com.kerkfleet.aimbientmusic.configuration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * YAML-based implementation of ConfigurationSection.
 * 
 * This implementation provides convenient access to hierarchical
 * configuration sections within the YAML configuration system.
 * Part of the Configuration Layer in the 5-layer architecture.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class YamlConfigurationSection implements ConfigurationSection {

    private final String sectionPath;
    private final IConfigurationManager configManager;

    /**
     * Creates a new YamlConfigurationSection.
     * 
     * @param sectionPath   the base path for this section
     * @param configManager the configuration manager to delegate to
     */
    public YamlConfigurationSection(String sectionPath, IConfigurationManager configManager) {
        this.sectionPath = Objects.requireNonNull(sectionPath, "sectionPath cannot be null");
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
    }

    @Override
    public String getSectionPath() {
        return sectionPath;
    }

    @Override
    public <T> T getValue(String key, Class<T> type) {
        return getValue(key, type, null);
    }

    @Override
    public <T> T getValue(String key, Class<T> type, T defaultValue) {
        Objects.requireNonNull(key, "key cannot be null");
        Objects.requireNonNull(type, "type cannot be null");

        String fullPath = buildFullPath(key);
        ConfigPath<T> configPath = ConfigPath.of(fullPath, type, defaultValue);

        return configManager.getConfig(configPath);
    }

    @Override
    public <T> void setValue(String key, T value) {
        Objects.requireNonNull(key, "key cannot be null");

        String fullPath = buildFullPath(key);

        @SuppressWarnings("unchecked")
        Class<T> type = (Class<T>) (value != null ? value.getClass() : Object.class);

        ConfigPath<T> configPath = ConfigPath.of(fullPath, type);
        configManager.updateConfig(configPath, value);
    }

    @Override
    public boolean hasKey(String key) {
        Objects.requireNonNull(key, "key cannot be null");

        String fullPath = buildFullPath(key);
        ConfigPath<Object> configPath = ConfigPath.of(fullPath, Object.class);

        return configManager.hasConfig(configPath);
    }

    @Override
    public Set<String> getKeys() {
        return getKeys(false);
    }

    @Override
    public Set<String> getKeys(boolean deep) {
        Set<String> allPaths = configManager.getSource().getAllPaths();
        String prefix = sectionPath.isEmpty() ? "" : sectionPath + ".";

        return allPaths.stream()
                .filter(path -> path.startsWith(prefix))
                .map(path -> path.substring(prefix.length()))
                .filter(relativePath -> deep || !relativePath.contains("."))
                .collect(Collectors.toSet());
    }

    @Override
    public ConfigurationSection getSection(String key) {
        Objects.requireNonNull(key, "key cannot be null");

        String newSectionPath = buildFullPath(key);
        return new YamlConfigurationSection(newSectionPath, configManager);
    }

    @Override
    public ConfigurationSection createSection(String key) {
        Objects.requireNonNull(key, "key cannot be null");

        // Create an empty section by setting a placeholder value
        setValue(key + "._placeholder", "");

        return getSection(key);
    }

    @Override
    public Map<String, Object> getValues() {
        return getValues(false);
    }

    @Override
    public Map<String, Object> getValues(boolean deep) {
        Map<String, Object> values = new HashMap<>();

        for (String key : getKeys(deep)) {
            Object value = getValue(key, Object.class);
            if (value != null) {
                values.put(key, value);
            }
        }

        return values;
    }

    @Override
    public String getString(String key) {
        return getValue(key, String.class);
    }

    @Override
    public String getString(String key, String defaultValue) {
        return getValue(key, String.class, defaultValue);
    }

    @Override
    public int getInt(String key) {
        return getInt(key, 0);
    }

    @Override
    public int getInt(String key, int defaultValue) {
        Integer value = getValue(key, Integer.class, defaultValue);
        return value != null ? value : defaultValue;
    }

    @Override
    public double getDouble(String key) {
        return getDouble(key, 0.0);
    }

    @Override
    public double getDouble(String key, double defaultValue) {
        Double value = getValue(key, Double.class, defaultValue);
        return value != null ? value : defaultValue;
    }

    @Override
    public boolean getBoolean(String key) {
        return getBoolean(key, false);
    }

    @Override
    public boolean getBoolean(String key, boolean defaultValue) {
        Boolean value = getValue(key, Boolean.class, defaultValue);
        return value != null ? value : defaultValue;
    }

    @Override
    public List<Object> getList(String key) {
        return getList(key, new ArrayList<>());
    }

    @Override
    public List<Object> getList(String key, List<Object> defaultValue) {
        @SuppressWarnings("unchecked")
        List<Object> value = getValue(key, (Class<List<Object>>) (Class<?>) List.class, defaultValue);
        return value != null ? value : defaultValue;
    }

    @Override
    public <T> List<T> getList(String key, Class<T> elementType) {
        List<Object> rawList = getList(key);
        if (rawList == null || rawList.isEmpty()) {
            return new ArrayList<>();
        }

        return rawList.stream()
                .filter(elementType::isInstance)
                .map(elementType::cast)
                .collect(Collectors.toList());
    }

    @Override
    public Object remove(String key) {
        Objects.requireNonNull(key, "key cannot be null");

        Object oldValue = getValue(key, Object.class);
        setValue(key, null);
        return oldValue;
    }

    @Override
    public boolean isEmpty() {
        return getKeys().isEmpty();
    }

    @Override
    public int size() {
        return getKeys().size();
    }

    @Override
    public void clear() {
        for (String key : getKeys()) {
            remove(key);
        }
    }

    /**
     * Builds the full configuration path by combining the section path with a key.
     * 
     * @param key the key within this section
     * @return the full configuration path
     */
    private String buildFullPath(String key) {
        if (sectionPath.isEmpty()) {
            return key;
        } else {
            return sectionPath + "." + key;
        }
    }

    @Override
    public String toString() {
        return "YamlConfigurationSection{" +
                "sectionPath='" + sectionPath + '\'' +
                ", keyCount=" + size() +
                '}';
    }
}
