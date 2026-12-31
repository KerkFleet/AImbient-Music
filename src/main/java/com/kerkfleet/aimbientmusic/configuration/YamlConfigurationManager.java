package com.kerkfleet.aimbientmusic.configuration;

import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.exceptions.ConfigurationException;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.ConfigurationChangedEvent;

/**
 * YAML-based configuration manager implementation.
 * 
 * This manager handles configuration loading, validation, hot-reloading,
 * and change notification for the AImbient Music system. It uses YAML
 * files for configuration storage and supports type-safe access.
 * Part of the Configuration Layer in the 5-layer architecture.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class YamlConfigurationManager implements IConfigurationManager {

    private static final Logger LOGGER = LogManager.getLogger(YamlConfigurationManager.class);

    // Dependencies
    private final IMusicEventBus eventBus;
    private final YamlConfigurationSource source;

    // Configuration cache and state
    private final ConcurrentHashMap<String, Object> configCache = new ConcurrentHashMap<>();
    private volatile boolean eventsEnabled = true;

    // Hot-reload monitoring
    private final ScheduledExecutorService reloadExecutor = Executors.newSingleThreadScheduledExecutor(
            r -> {
                Thread t = new Thread(r, "ConfigReloadMonitor");
                t.setDaemon(true);
                return t;
            });
    private ScheduledFuture<?> reloadTask;
    private volatile long lastCheckedModification = -1;

    /**
     * Creates a new YamlConfigurationManager.
     * 
     * @param configFile   path to the main configuration file
     * @param defaultsFile path to the defaults configuration file
     * @param eventBus     event bus for publishing configuration change events
     */
    public YamlConfigurationManager(Path configFile, Path defaultsFile, IMusicEventBus eventBus) {
        this.eventBus = Objects.requireNonNull(eventBus, "eventBus cannot be null");
        this.source = new YamlConfigurationSource(configFile, defaultsFile);

        // Start hot-reload monitoring
        startHotReloadMonitoring();

        LOGGER.info("YAML Configuration Manager initialized with config: {}", configFile);
    }

    @Override
    public <T> T getConfig(ConfigPath<T> path) {
        Objects.requireNonNull(path, "path cannot be null");

        try {
            // Check cache first
            String pathKey = path.getPath();
            Object cached = configCache.get(pathKey);

            if (cached != null && path.getType().isInstance(cached)) {
                return path.getType().cast(cached);
            }

            // Load from source
            T value = source.getValue(path);

            // Cache the value if found
            if (value != null) {
                configCache.put(pathKey, value);
            }

            return value;

        } catch (Exception e) {
            LOGGER.error("Error getting configuration for path {}: {}", path.getPath(), e.getMessage(), e);

            // Return default value if available
            if (path.hasDefaultValue()) {
                return path.getDefaultValue();
            }

            throw new ConfigurationException("Failed to get configuration value", e, path.getPath(), null);
        }
    }

    @Override
    public <T> void updateConfig(ConfigPath<T> path, T value) {
        Objects.requireNonNull(path, "path cannot be null");

        try {
            // Get old value for event
            T oldValue = getConfig(path);

            // Validate new value
            validateConfigurationValue(path, value);

            // Update source
            source.setValue(path, value);

            // Update cache
            configCache.put(path.getPath(), value);

            // Publish change event if events are enabled
            if (eventsEnabled) {
                eventBus.publish(new ConfigurationChangedEvent(
                        path.getPath(),
                        oldValue,
                        value,
                        "manual update"));
            }

            LOGGER.info("Configuration updated: {} = {} (was: {})", path.getPath(), value, oldValue);

        } catch (Exception e) {
            LOGGER.error("Error updating configuration for path {}: {}", path.getPath(), e.getMessage(), e);
            throw new ConfigurationException("Failed to update configuration value", e, path.getPath(), value);
        }
    }

    /**
     * True when the user YAML file contains {@code path}. Defaults alone do
     * not count.
     *
     * @param path configuration path
     * @return whether the loaded user file has the key
     */
    boolean hasLoadedPath(String path) {
        return source.hasLoadedPath(path);
    }

    /**
     * Raw loaded value, falling back to defaults. Unlike {@link #getConfig},
     * this does not coerce types, so invalid cache values stay visible.
     *
     * @param path configuration path
     * @return raw value or null
     */
    Object rawValue(String path) {
        return source.getValue(ConfigPath.of(path, Object.class));
    }

    /**
     * Writes the given user-file values and saves once. In-memory values stay
     * even when the save fails.
     *
     * @param values path-to-value map
     */
    void persistLoadedValues(Map<String, Object> values) {
        replaceLoadedValues(values);
        source.save();
    }

    /**
     * Writes user-file values in memory without saving. The next normal save
     * writes them to disk.
     *
     * @param values path-to-value map
     */
    void replaceLoadedValues(Map<String, Object> values) {
        Objects.requireNonNull(values, "values cannot be null");
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            source.setLoadedValue(entry.getKey(), entry.getValue());
            if (entry.getValue() != null) {
                configCache.put(entry.getKey(), entry.getValue());
            }
        }
    }

    @Override
    public boolean hasConfig(ConfigPath<?> path) {
        Objects.requireNonNull(path, "path cannot be null");
        return source.hasPath(path);
    }

    @Override
    public ConfigurationSection getSection(String sectionPath) {
        Objects.requireNonNull(sectionPath, "sectionPath cannot be null");
        return new YamlConfigurationSection(sectionPath, this);
    }

    @Override
    public void reload() {
        LOGGER.info("Manually reloading configuration");

        try {
            // Store old configuration for comparison
            var oldConfigCache = new ConcurrentHashMap<>(configCache);

            // Reload source
            source.reload();

            // Clear cache to force fresh loading
            configCache.clear();

            // Compare and publish change events if enabled
            if (eventsEnabled) {
                publishReloadChangeEvents(oldConfigCache);
            }

            // Update modification time
            lastCheckedModification = source.getLastModified();

            LOGGER.info("Configuration reloaded successfully");

        } catch (Exception e) {
            LOGGER.error("Error reloading configuration: {}", e.getMessage(), e);
            throw new ConfigurationException("Failed to reload configuration", e);
        }
    }

    @Override
    public boolean validateConfiguration() {
        try {
            return source.validate();
        } catch (Exception e) {
            LOGGER.error("Configuration validation failed: {}", e.getMessage(), e);
            return false;
        }
    }

    @Override
    public ConfigurationSource getSource() {
        return source;
    }

    @Override
    public void setEventsEnabled(boolean enabled) {
        boolean wasEnabled = this.eventsEnabled;
        this.eventsEnabled = enabled;

        if (wasEnabled != enabled) {
            LOGGER.debug("Configuration events {}", enabled ? "enabled" : "disabled");
        }
    }

    @Override
    public boolean areEventsEnabled() {
        return eventsEnabled;
    }

    /**
     * Starts the hot-reload monitoring task.
     * Checks for file changes every 5 seconds.
     */
    private void startHotReloadMonitoring() {
        lastCheckedModification = source.getLastModified();

        reloadTask = reloadExecutor.scheduleAtFixedRate(() -> {
            try {
                long currentModification = source.getLastModified();

                if (currentModification > lastCheckedModification && currentModification > 0) {
                    LOGGER.debug("Configuration file change detected, reloading...");
                    reload();
                }

            } catch (Exception e) {
                LOGGER.debug("Error during hot-reload check: {}", e.getMessage());
                // Don't log at error level as this runs frequently
            }
        }, 5, 5, TimeUnit.SECONDS);

        LOGGER.debug("Hot-reload monitoring started");
    }

    /**
     * Stops the hot-reload monitoring task.
     */
    public void shutdown() {
        if (reloadTask != null && !reloadTask.isCancelled()) {
            reloadTask.cancel(false);
        }

        reloadExecutor.shutdown();

        try {
            if (!reloadExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                reloadExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            reloadExecutor.shutdownNow();
        }

        LOGGER.debug("Configuration manager shutdown complete");
    }

    /**
     * Validates a configuration value before setting it.
     * 
     * @param path  the configuration path
     * @param value the value to validate
     * @throws ConfigurationException if validation fails
     */
    private <T> void validateConfigurationValue(ConfigPath<T> path, T value) {
        // Basic type validation
        if (value != null && !path.getType().isInstance(value)) {
            throw new ConfigurationException(
                    "Value type mismatch for " + path.getPath() +
                            ": expected " + path.getType().getSimpleName() +
                            ", got " + value.getClass().getSimpleName(),
                    path.getPath(),
                    value);
        }

        // Additional validation based on path
        validateSpecificConfigurationValue(path, value);
    }

    /**
     * Performs path-specific validation for configuration values.
     * 
     * @param path  the configuration path
     * @param value the value to validate
     * @throws ConfigurationException if validation fails
     */
    private <T> void validateSpecificConfigurationValue(ConfigPath<T> path, T value) {
        String pathStr = path.getPath();

        // Volume validation (0.0 to 1.0)
        if (pathStr.contains("volume") && value instanceof Number) {
            double doubleValue = ((Number) value).doubleValue();
            if (doubleValue < 0.0 || doubleValue > 1.0) {
                throw new ConfigurationException(
                        "Volume values must be between 0.0 and 1.0",
                        pathStr,
                        value);
            }
        }

        // Probability validation (0.0 to 1.0)
        if (pathStr.contains("probability") && value instanceof Number) {
            double doubleValue = ((Number) value).doubleValue();
            if (doubleValue < 0.0 || doubleValue > 1.0) {
                throw new ConfigurationException(
                        "Probability values must be between 0.0 and 1.0",
                        pathStr,
                        value);
            }
        }

        // Duration validation (positive values)
        if ((pathStr.contains("duration") || pathStr.contains("timeout")) && value instanceof Number) {
            double doubleValue = ((Number) value).doubleValue();
            if (doubleValue < 0.0) {
                throw new ConfigurationException(
                        "Duration values must be positive",
                        pathStr,
                        value);
            }
        }

        // URL validation
        if (pathStr.contains("url") && value instanceof String) {
            String stringValue = (String) value;
            if (!stringValue.isEmpty() && !stringValue.startsWith("http://") && !stringValue.startsWith("https://")) {
                throw new ConfigurationException(
                        "URL values must start with http:// or https://",
                        pathStr,
                        value);
            }
        }
    }

    /**
     * Publishes configuration change events after a reload.
     * 
     * @param oldConfigCache the configuration cache before reload
     */
    private void publishReloadChangeEvents(ConcurrentHashMap<String, Object> oldConfigCache) {
        // This is a simplified approach - in a full implementation, we would
        // need to compare the entire configuration tree, but for now we'll
        // just publish a general reload event

        try {
            eventBus.publish(new ConfigurationChangedEvent(
                    "configuration.reload",
                    "reloaded",
                    "reloaded",
                    "hot reload"));
        } catch (Exception e) {
            LOGGER.warn("Error publishing reload change events: {}", e.getMessage());
        }
    }
}
