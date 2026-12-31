package com.kerkfleet.aimbientmusic.configuration;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import com.kerkfleet.aimbientmusic.domain.exceptions.ConfigurationException;

/**
 * YAML-based configuration source implementation.
 * 
 * This implementation reads and writes configuration data from YAML files,
 * supports hot-reloading, and maintains default values from a separate
 * defaults file. Saves are grouped nested YAML. Flat dotted keys and nested
 * maps both load. Keys that are not in the defaults file are omitted on save.
 * Part of the Configuration Layer.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class YamlConfigurationSource implements ConfigurationSource {

    private static final Logger LOGGER = LogManager.getLogger(YamlConfigurationSource.class);

    /**
     * Sibling order for grouped output. Keys missing from this list sort
     * alphabetically after the known groups.
     */
    private static final Map<String, Integer> KEY_ORDER = keyOrder();

    private final Path configFile;
    private final Path defaultsFile;
    private final Path backupDirectory;
    private final Yaml yaml;

    // Configuration data cache
    private final Map<String, Object> configData = new ConcurrentHashMap<>();
    private final Map<String, Object> defaultsData = new ConcurrentHashMap<>();

    // File monitoring
    private volatile long lastModified = -1;
    private volatile boolean isAvailable = false;

    /**
     * Creates a new YamlConfigurationSource.
     * 
     * @param configFile   path to the main configuration file
     * @param defaultsFile path to the defaults configuration file
     */
    public YamlConfigurationSource(Path configFile, Path defaultsFile) {
        this.configFile = Objects.requireNonNull(configFile, "configFile cannot be null");
        this.defaultsFile = Objects.requireNonNull(defaultsFile, "defaultsFile cannot be null");
        Path parent = configFile.getParent();
        if (parent == null) {
            throw new ConfigurationException("configFile must have a parent directory: " + configFile);
        }
        this.backupDirectory = parent.resolve("backups");

        // Block style keeps groups nested. A wide line and unicode scalars
        // keep the saved text stable across a load/save round-trip.
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setPrettyFlow(false);
        options.setIndent(2);
        options.setWidth(1000);
        options.setSplitLines(false);
        options.setAllowUnicode(true);

        SafeConstructor constructor = new SafeConstructor(new org.yaml.snakeyaml.LoaderOptions());
        org.yaml.snakeyaml.representer.Representer representer = new org.yaml.snakeyaml.representer.Representer(
                options);
        this.yaml = new Yaml(constructor, representer, options);

        // Load initial configuration
        loadConfiguration();
    }

    @Override
    public <T> T getValue(ConfigPath<T> path) {
        Objects.requireNonNull(path, "path cannot be null");

        try {
            Object value = getValueFromMap(configData, path.getPath());

            // If not found in config, try defaults
            if (value == null) {
                value = getValueFromMap(defaultsData, path.getPath());
            }

            // If still not found, use ConfigPath default
            if (value == null && path.hasDefaultValue()) {
                return path.getDefaultValue();
            }

            // Type conversion and validation
            if (value != null && path.getType().isInstance(value)) {
                return path.getType().cast(value);
            } else if (value != null) {
                // Attempt type conversion
                return convertValue(value, path.getType());
            }

            return null;

        } catch (Exception e) {
            LOGGER.warn("Error getting configuration value for {}: {}", path.getPath(), e.getMessage());
            return path.hasDefaultValue() ? path.getDefaultValue() : null;
        }
    }

    @Override
    public <T> void setValue(ConfigPath<T> path, T value) {
        Objects.requireNonNull(path, "path cannot be null");

        try {
            setValueInMap(configData, path.getPath(), value);
            save();

        } catch (Exception e) {
            LOGGER.error("Error setting configuration value for {}: {}", path.getPath(), e.getMessage(), e);
            throw new ConfigurationException("Failed to set configuration value", e, path.getPath(), value);
        }
    }

    @Override
    public <T> T getDefaultValue(ConfigPath<T> path) {
        Objects.requireNonNull(path, "path cannot be null");

        Object value = getValueFromMap(defaultsData, path.getPath());

        if (value != null && path.getType().isInstance(value)) {
            return path.getType().cast(value);
        } else if (value != null) {
            try {
                return convertValue(value, path.getType());
            } catch (Exception e) {
                LOGGER.warn("Error converting default value for {}: {}", path.getPath(), e.getMessage());
            }
        }

        return path.hasDefaultValue() ? path.getDefaultValue() : null;
    }

    @Override
    public boolean hasPath(ConfigPath<?> path) {
        return getValueFromMap(configData, path.getPath()) != null ||
                getValueFromMap(defaultsData, path.getPath()) != null;
    }

    /**
     * True when the user config file, not only defaults, contains {@code path}.
     *
     * @param path configuration path
     * @return whether the loaded user file has the key
     */
    public boolean hasLoadedPath(String path) {
        return path != null && configData.containsKey(path);
    }

    /**
     * Writes a user-file value without saving. The caller must {@link #save()}.
     *
     * @param path  configuration path
     * @param value value to store
     */
    public void setLoadedValue(String path, Object value) {
        Objects.requireNonNull(path, "path cannot be null");
        setValueInMap(configData, path, value);
    }

    @Override
    public Set<String> getAllPaths() {
        Set<String> allPaths = new HashSet<>();
        allPaths.addAll(getPathsFromMap(configData, ""));
        allPaths.addAll(getPathsFromMap(defaultsData, ""));
        return allPaths;
    }

    @Override
    public Set<String> getPathsInSection(String sectionPath) {
        Set<String> sectionPaths = new HashSet<>();
        String prefix = sectionPath.isEmpty() ? "" : sectionPath + ".";

        for (String path : getAllPaths()) {
            if (path.startsWith(prefix)) {
                sectionPaths.add(path);
            }
        }

        return sectionPaths;
    }

    @Override
    public void reload() {
        LOGGER.info("Reloading configuration from {}", configFile);
        loadConfiguration();
    }

    @Override
    public void save() {
        try {
            // Ensure parent directory exists
            Path parent = configFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }

            // Write known keys as grouped nested YAML. Retired and unknown keys
            // stay out of the file and are not logged.
            try (Writer writer = Files.newBufferedWriter(configFile, StandardCharsets.UTF_8)) {
                yaml.dump(nest(keysToPersist()), writer);
            }

            // Update last modified time
            lastModified = Files.getLastModifiedTime(configFile).toMillis();

            LOGGER.debug("Configuration saved to {}", configFile);

        } catch (IOException e) {
            LOGGER.error("Error saving configuration to {}: {}", configFile, e.getMessage(), e);
            throw new ConfigurationException("Failed to save configuration", e);
        }
    }

    @Override
    public boolean isAvailable() {
        return isAvailable;
    }

    @Override
    public long getLastModified() {
        return lastModified;
    }

    @Override
    public String getSourceDescription() {
        return "YAML configuration: " + configFile.toString();
    }

    @Override
    public boolean validate() {
        try {
            // Check if files exist and are readable
            if (!Files.exists(defaultsFile) || !Files.isReadable(defaultsFile)) {
                LOGGER.error("Defaults file not found or not readable: {}", defaultsFile);
                return false;
            }

            // Try to parse both files
            if (Files.exists(configFile)) {
                try (FileInputStream fis = new FileInputStream(configFile.toFile())) {
                    yaml.load(fis);
                }
            }

            try (FileInputStream fis = new FileInputStream(defaultsFile.toFile())) {
                yaml.load(fis);
            }

            return true;

        } catch (IOException | RuntimeException e) {
            LOGGER.error("Configuration validation failed: {}", e.getMessage(), e);
            return false;
        }
    }

    @Override
    public void createBackup(String backupName) {
        if (!Files.exists(configFile)) {
            LOGGER.debug("No configuration file to backup: {}", configFile);
            return;
        }

        try {
            // Create backup directory if it doesn't exist
            Files.createDirectories(backupDirectory);

            // Create backup filename with timestamp
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
            String backupFileName = String.format("%s_%s.yml", backupName, timestamp);
            Path backupPath = backupDirectory.resolve(backupFileName);

            // Copy configuration file to backup
            Files.copy(configFile, backupPath, StandardCopyOption.REPLACE_EXISTING);

            LOGGER.info("Configuration backup created: {}", backupPath);

        } catch (IOException e) {
            LOGGER.error("Error creating configuration backup: {}", e.getMessage(), e);
            throw new ConfigurationException("Failed to create backup", e);
        }
    }

    @Override
    public void restoreBackup(String backupName) {
        try {
            // Find the most recent backup with the given name
            if (!Files.exists(backupDirectory)) {
                throw new ConfigurationException("Backup directory does not exist: " + backupDirectory);
            }

            Optional<Path> backupFile = Files.list(backupDirectory)
                    .filter(path -> fileName(path).startsWith(backupName + "_"))
                    .filter(path -> fileName(path).endsWith(".yml"))
                    .max(Comparator.comparing(YamlConfigurationSource::fileName));

            if (backupFile.isEmpty()) {
                throw new ConfigurationException("No backup found with name: " + backupName);
            }

            // Restore backup
            Files.copy(backupFile.get(), configFile, StandardCopyOption.REPLACE_EXISTING);

            // Reload configuration
            reload();

            LOGGER.info("Configuration restored from backup: {}", backupFile.get());

        } catch (IOException e) {
            LOGGER.error("Error restoring configuration backup: {}", e.getMessage(), e);
            throw new ConfigurationException("Failed to restore backup", e);
        }
    }

    /**
     * Loads configuration data from both config and defaults files.
     */
    private void loadConfiguration() {
        try {
            // Load defaults first
            if (Files.exists(defaultsFile)) {
                try (FileInputStream fis = new FileInputStream(defaultsFile.toFile())) {
                    Object defaultsObj = yaml.load(fis);
                    if (defaultsObj instanceof Map) {
                        defaultsData.clear();
                        flattenMap((Map<?, ?>) defaultsObj, "", defaultsData);
                    }
                }
                LOGGER.debug("Loaded {} default configuration values", defaultsData.size());
            } else {
                LOGGER.warn("Defaults file not found: {}", defaultsFile);
            }

            // Load user configuration (create from defaults if it doesn't exist)
            if (Files.exists(configFile)) {
                try (FileInputStream fis = new FileInputStream(configFile.toFile())) {
                    Object configObj = yaml.load(fis);
                    if (configObj instanceof Map) {
                        configData.clear();
                        flattenMap((Map<?, ?>) configObj, "", configData);
                    }
                }
                lastModified = Files.getLastModifiedTime(configFile).toMillis();
                LOGGER.debug("Loaded {} configuration values from {}", configData.size(), configFile);
            } else {
                // Create initial config file from defaults
                if (!defaultsData.isEmpty()) {
                    LOGGER.info("Creating initial configuration file from defaults: {}", configFile);
                    configData.putAll(defaultsData);
                    save();
                }
            }

            isAvailable = true;

        } catch (IOException | RuntimeException e) {
            LOGGER.error("Error loading configuration: {}", e.getMessage(), e);
            isAvailable = false;
            throw new ConfigurationException("Failed to load configuration", e);
        }
    }

    /**
     * Gets a value from a nested map using a dot-separated path.
     */
    private Object getValueFromMap(Map<String, Object> map, String path) {
        return map.get(path);
    }

    /**
     * Sets a value in a nested map using a dot-separated path.
     */
    private void setValueInMap(Map<String, Object> map, String path, Object value) {
        map.put(path, value);
    }

    /**
     * Keys written to disk. When defaults are loaded, keys absent from that
     * file are retired or unknown and are left out. An empty defaults file
     * keeps every loaded key so a missing defaults resource does not wipe a
     * user file.
     */
    private Map<String, Object> keysToPersist() {
        Map<String, Object> persisted = new LinkedHashMap<>();
        boolean keepAll = defaultsData.isEmpty();
        for (Map.Entry<String, Object> entry : configData.entrySet()) {
            if (keepAll || defaultsData.containsKey(entry.getKey())) {
                persisted.put(entry.getKey(), entry.getValue());
            }
        }
        return persisted;
    }

    /**
     * Rebuilds a dot-key map as nested maps with a stable group order.
     */
    private Map<String, Object> nest(Map<String, Object> flat) {
        Map<String, Object> root = newOrderedMap();
        Map<Object, Map<String, Object>> nestedNodes = new IdentityHashMap<>();
        nestedNodes.put(root, root);
        for (Map.Entry<String, Object> entry : flat.entrySet()) {
            String path = entry.getKey();
            if (path == null || path.isEmpty()) {
                continue;
            }
            String[] parts = path.split("\\.", -1);
            Map<String, Object> cursor = root;
            boolean skip = false;
            for (int index = 0; index < parts.length - 1; index++) {
                String part = parts[index];
                if (part.isEmpty()) {
                    skip = true;
                    break;
                }
                Object existing = cursor.get(part);
                Map<String, Object> child = nestedNodes.get(existing);
                if (child == null) {
                    child = newOrderedMap();
                    cursor.put(part, child);
                    nestedNodes.put(child, child);
                }
                cursor = child;
            }
            if (skip) {
                continue;
            }
            String leaf = parts[parts.length - 1];
            if (leaf.isEmpty() || nestedNodes.containsKey(cursor.get(leaf))) {
                continue;
            }
            cursor.put(leaf, entry.getValue());
        }
        return root;
    }

    private static Map<String, Object> newOrderedMap() {
        return new TreeMap<>(YamlConfigurationSource::compareKeys);
    }

    private static int compareKeys(String left, String right) {
        int leftOrder = KEY_ORDER.getOrDefault(left, Integer.MAX_VALUE);
        int rightOrder = KEY_ORDER.getOrDefault(right, Integer.MAX_VALUE);
        if (leftOrder != rightOrder) {
            return Integer.compare(leftOrder, rightOrder);
        }
        return left.compareTo(right);
    }

    private static Map<String, Integer> keyOrder() {
        List<String> keys = List.of(
                "music_system",
                "connection",
                "library",
                "player_settings",
                "audio",
                "debug",
                "algorithm",
                "volume",
                "playback",
                "combat_detection",
                "biome_categorization",
                "enabled",
                "music_frequency",
                "track_length",
                "generation_frequency",
                "master",
                "fade_in_duration",
                "fade_out_duration",
                "crossfade_curve",
                "duck_level",
                "duck_duration_ms",
                "disable_vanilla_music",
                "boss_proximity_radius_blocks",
                "generation_wait_seconds",
                "min_play_seconds",
                "loop_cap",
                "reentry_cooldown_seconds",
                "marathon_seconds",
                "marathon_breather_seconds",
                "enable_logging",
                "forest_tags",
                "plains_tags",
                "mountain_tags",
                "desert_tags",
                "jungle_tags",
                "savanna_tags",
                "water_tags",
                "frozen_tags",
                "swamp_tags",
                "cave_tags",
                "temperature_threshold",
                "enable_temperature_fallback",
                "nether_category_override",
                "end_category_override",
                "log_categorization_decisions",
                "mode",
                "server_url",
                "free_pack_catalog_url",
                "free_pack_download_consent",
                "free_pack_cache_mb",
                "free_pack_cache_limit_migrated",
                "session_cache_mb",
                "llm_base_url",
                "llm_model",
                "stability",
                "model",
                "hourly_generation_cap",
                "max_cache_mb");
        Map<String, Integer> order = new HashMap<>();
        for (int index = 0; index < keys.size(); index++) {
            order.put(keys.get(index), index);
        }
        return Map.copyOf(order);
    }

    /**
     * Flattens a nested map into a flat map with dot-separated keys.
     * A dotted scalar key is kept as one path so older flat files still load.
     */
    private void flattenMap(Map<?, ?> nested, String prefix, Map<String, Object> flat) {
        for (Map.Entry<?, ?> entry : nested.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey().toString() : prefix + "." + entry.getKey().toString();

            if (entry.getValue() instanceof Map) {
                flattenMap((Map<?, ?>) entry.getValue(), key, flat);
            } else {
                flat.put(key, entry.getValue());
            }
        }
    }

    /**
     * Gets all paths from a flattened map.
     */
    private Set<String> getPathsFromMap(Map<String, Object> map, String prefix) {
        if (prefix.isEmpty()) {
            return new HashSet<>(map.keySet());
        } else {
            return map.keySet().stream()
                    .filter(path -> path.startsWith(prefix + "."))
                    .collect(Collectors.toSet());
        }
    }

    /**
     * Converts a value to the specified type.
     */
    @SuppressWarnings("unchecked")
    private <T> T convertValue(Object value, Class<T> targetType) {
        if (value == null) {
            return null;
        }
        if (targetType.isInstance(value)) {
            return targetType.cast(value);
        }

        // Handle common type conversions
        if (targetType == String.class) {
            return (T) value.toString();
        } else if (targetType == Integer.class || targetType == int.class) {
            if (value instanceof Number) {
                return (T) Integer.valueOf(((Number) value).intValue());
            } else {
                return (T) Integer.valueOf(value.toString());
            }
        } else if (targetType == Double.class || targetType == double.class) {
            if (value instanceof Number) {
                return (T) Double.valueOf(((Number) value).doubleValue());
            } else {
                return (T) Double.valueOf(value.toString());
            }
        } else if (targetType == Boolean.class || targetType == boolean.class) {
            if (value instanceof Boolean) {
                return (T) value;
            } else {
                return (T) Boolean.valueOf(value.toString());
            }
        } else if (targetType == Float.class || targetType == float.class) {
            if (value instanceof Number) {
                return (T) Float.valueOf(((Number) value).floatValue());
            } else {
                return (T) Float.valueOf(value.toString());
            }
        } else if (targetType == Long.class || targetType == long.class) {
            if (value instanceof Number) {
                return (T) Long.valueOf(((Number) value).longValue());
            } else {
                return (T) Long.valueOf(value.toString());
            }
        }

        throw new IllegalArgumentException("Cannot convert " + value.getClass().getSimpleName() +
                " to " + targetType.getSimpleName());
    }

    private static String fileName(Path path) {
        Path name = path.getFileName();
        return name == null ? "" : name.toString();
    }
}
