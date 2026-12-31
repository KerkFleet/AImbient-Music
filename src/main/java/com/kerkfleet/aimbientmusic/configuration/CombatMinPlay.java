package com.kerkfleet.aimbientmusic.configuration;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Reads {@code music_system.algorithm.combat_detection.min_play_seconds}.
 * Missing or unset values use 15.0. The old bundled default 25.0 migrates
 * once to 15.0.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class CombatMinPlay {

    /** Old bundled default that migrates to {@link CombatLoopLimits#DEFAULT_MIN_PLAY_SECONDS}. */
    public static final double LEGACY_DEFAULT_SECONDS = 25.0;

    private static final Logger LOGGER = LogManager.getLogger(CombatMinPlay.class);
    private static final AtomicBoolean SAVE_WARNED = new AtomicBoolean(false);

    private CombatMinPlay() {
    }

    /**
     * Migrates an old {@code 25.0} default once, then reads the current value.
     *
     * @param config configuration manager, may be null
     * @return configured seconds, or null when the manager is missing
     */
    public static Double loadSeconds(IConfigurationManager config) {
        if (config == null) {
            return null;
        }
        migrateIfNeeded(config);
        return readSeconds(config);
    }

    static void resetWarnFlagsForTests() {
        SAVE_WARNED.set(false);
    }

    private static void migrateIfNeeded(IConfigurationManager config) {
        if (isMigrated(config)) {
            return;
        }
        boolean userHasKey = hasUserPath(
                config, MusicConfigDefaults.CombatDetection.MIN_PLAY_SECONDS.getPath());
        Object raw = readRaw(config);
        Object migratedValue;
        boolean rewrite = false;
        if (!userHasKey || raw == null || isLegacyDefault(raw)) {
            migratedValue = Double.valueOf(CombatLoopLimits.DEFAULT_MIN_PLAY_SECONDS);
            rewrite = true;
        } else {
            migratedValue = raw;
        }
        persistMigration(config, rewrite, migratedValue);
    }

    private static boolean isMigrated(IConfigurationManager config) {
        Object raw = readPath(config, MusicConfigDefaults.CombatDetection.MIN_PLAY_MIGRATED.getPath());
        if (raw instanceof Boolean flag) {
            return flag.booleanValue();
        }
        if (raw == null) {
            return false;
        }
        return Boolean.parseBoolean(raw.toString().trim());
    }

    private static boolean isLegacyDefault(Object raw) {
        Double seconds = numericSeconds(raw);
        return seconds != null && seconds.doubleValue() == LEGACY_DEFAULT_SECONDS;
    }

    private static Double readSeconds(IConfigurationManager config) {
        Object raw = readRaw(config);
        if (raw == null) {
            return null;
        }
        Double seconds = numericSeconds(raw);
        return seconds;
    }

    private static Double numericSeconds(Object raw) {
        if (raw instanceof Number number) {
            double value = number.doubleValue();
            return Double.isFinite(value) ? Double.valueOf(value) : null;
        }
        if (raw instanceof String text) {
            String trimmed = text.trim();
            if (trimmed.isEmpty()) {
                return null;
            }
            try {
                double parsed = Double.parseDouble(trimmed);
                return Double.isFinite(parsed) ? Double.valueOf(parsed) : null;
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

    private static void persistMigration(
            IConfigurationManager config, boolean rewrite, Object migratedValue) {
        if (!(config instanceof YamlConfigurationManager yaml)) {
            return;
        }
        Map<String, Object> values = new LinkedHashMap<>();
        if (rewrite) {
            values.put(MusicConfigDefaults.CombatDetection.MIN_PLAY_SECONDS.getPath(), migratedValue);
        }
        values.put(MusicConfigDefaults.CombatDetection.MIN_PLAY_MIGRATED.getPath(), Boolean.TRUE);
        try {
            yaml.persistLoadedValues(values);
        } catch (RuntimeException failure) {
            if (SAVE_WARNED.compareAndSet(false, true)) {
                LOGGER.warn(
                        "Could not save {}; using the migrated combat play floor for this session",
                        MusicConfigDefaults.CombatDetection.MIN_PLAY_MIGRATED.getPath());
            }
        }
    }

    private static Object readRaw(IConfigurationManager config) {
        return readPath(config, MusicConfigDefaults.CombatDetection.MIN_PLAY_SECONDS.getPath());
    }

    private static Object readPath(IConfigurationManager config, String path) {
        try {
            if (config instanceof YamlConfigurationManager yaml) {
                return yaml.rawValue(path);
            }
            if (config.getSource() != null) {
                return config.getSource().getValue(ConfigPath.of(path, Object.class));
            }
            Object raw = config.getConfig(ConfigPath.of(path, Object.class));
            if (raw != null) {
                return raw;
            }
            if (MusicConfigDefaults.CombatDetection.MIN_PLAY_SECONDS.getPath().equals(path)) {
                return config.getConfig(MusicConfigDefaults.CombatDetection.MIN_PLAY_SECONDS);
            }
            if (MusicConfigDefaults.CombatDetection.MIN_PLAY_MIGRATED.getPath().equals(path)) {
                return config.getConfig(MusicConfigDefaults.CombatDetection.MIN_PLAY_MIGRATED);
            }
            return null;
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not read {}: {}", path, failure.getMessage());
            return null;
        }
    }

    private static boolean hasUserPath(IConfigurationManager config, String path) {
        if (config instanceof YamlConfigurationManager yaml) {
            return yaml.hasLoadedPath(path);
        }
        try {
            return config.getSource() != null && config.getSource().getAllPaths().contains(path);
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not inspect {}: {}", path, failure.getMessage());
            return false;
        }
    }
}
