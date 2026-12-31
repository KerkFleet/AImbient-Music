package com.kerkfleet.aimbientmusic.configuration;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Reads {@code music_system.audio.playback.fade_in_duration}.
 * {@code auto} keeps the random 2.0-6.0 s ambient start fade. A number is a
 * fixed fade clamped to 0.5-15.0 s. Missing or invalid values mean auto.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class FadeInDuration {

    /** YAML token that keeps the random ambient start fade. */
    public static final String AUTO = "auto";

    /** Old bundled default that migrates to {@link #AUTO}. */
    public static final double LEGACY_DEFAULT_SECONDS = 2.0;

    /** Shortest allowed fixed fade-in length in seconds. */
    public static final double MIN_SECONDS = 0.5;

    /** Longest allowed fixed fade-in length in seconds. */
    public static final double MAX_SECONDS = 15.0;

    private static final Logger LOGGER = LogManager.getLogger(FadeInDuration.class);
    private static final AtomicBoolean INVALID_WARNED = new AtomicBoolean(false);

    private final boolean auto;
    private final long millis;

    private FadeInDuration(boolean auto, long millis) {
        this.auto = auto;
        this.millis = millis;
    }

    /**
     * Random ambient start fade.
     *
     * @return auto fade
     */
    public static FadeInDuration auto() {
        return new FadeInDuration(true, 0L);
    }

    /**
     * Migrates an old {@code 2.0} default once, then reads the current value.
     *
     * @param config configuration manager, may be null
     * @return resolved fade-in
     */
    public static FadeInDuration load(IConfigurationManager config) {
        if (config == null) {
            return auto();
        }
        migrateIfNeeded(config);
        return parse(readRaw(config), true);
    }

    /**
     * True when ambient starts should keep the random 2.0-6.0 s fade.
     *
     * @return whether the fade is auto
     */
    public boolean autoFade() {
        return auto;
    }

    /**
     * Fixed fade length in milliseconds, or 0 when {@link #autoFade()} is true.
     *
     * @return milliseconds
     */
    public long millis() {
        return millis;
    }

    static void resetWarnFlagsForTests() {
        INVALID_WARNED.set(false);
    }

    static FadeInDuration parse(Object raw, boolean warnInvalid) {
        if (raw == null) {
            return auto();
        }
        if (raw instanceof String text) {
            String trimmed = text.trim();
            if (trimmed.isEmpty() || AsciiText.equalsIgnoreCase(AUTO, trimmed)) {
                return auto();
            }
            Double parsed = parseNumber(trimmed);
            if (parsed == null) {
                warnInvalid(raw, warnInvalid);
                return auto();
            }
            return fixed(parsed.doubleValue(), warnInvalid);
        }
        if (raw instanceof Number number) {
            return fixed(number.doubleValue(), warnInvalid);
        }
        warnInvalid(raw, warnInvalid);
        return auto();
    }

    private static FadeInDuration fixed(double seconds, boolean warnInvalid) {
        if (!Double.isFinite(seconds)) {
            warnInvalid(Double.valueOf(seconds), warnInvalid);
            return auto();
        }
        double clamped = seconds;
        if (clamped < MIN_SECONDS) {
            clamped = MIN_SECONDS;
        } else if (clamped > MAX_SECONDS) {
            clamped = MAX_SECONDS;
        }
        return new FadeInDuration(false, Math.round(clamped * 1_000.0d));
    }

    private static void migrateIfNeeded(IConfigurationManager config) {
        if (isMigrated(config)) {
            return;
        }
        boolean userHasKey = hasUserPath(
                config, MusicConfigDefaults.Audio.PLAYBACK_FADE_IN_DURATION.getPath());
        Object raw = readRaw(config);
        Object migratedValue;
        boolean rewrite = false;
        if (!userHasKey || isLegacyDefault(raw) || raw == null) {
            migratedValue = AUTO;
            rewrite = true;
        } else if (raw instanceof String text && AsciiText.equalsIgnoreCase(AUTO, text.trim())) {
            migratedValue = AUTO;
        } else if (numericSeconds(raw) != null) {
            migratedValue = raw;
        } else {
            migratedValue = AUTO;
            rewrite = true;
        }
        persistMigration(config, rewrite, migratedValue);
    }

    private static boolean isMigrated(IConfigurationManager config) {
        Object raw = readPath(config, MusicConfigDefaults.Audio.PLAYBACK_FADE_IN_MIGRATED.getPath());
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

    private static Double numericSeconds(Object raw) {
        if (raw instanceof Number number) {
            double value = number.doubleValue();
            return Double.isFinite(value) ? Double.valueOf(value) : null;
        }
        if (raw instanceof String text) {
            return parseNumber(text.trim());
        }
        return null;
    }

    private static Double parseNumber(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            double parsed = Double.parseDouble(text);
            return Double.isFinite(parsed) ? Double.valueOf(parsed) : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static void persistMigration(
            IConfigurationManager config, boolean rewrite, Object migratedValue) {
        if (!(config instanceof YamlConfigurationManager yaml)) {
            return;
        }
        Map<String, Object> values = new LinkedHashMap<>();
        if (rewrite) {
            values.put(MusicConfigDefaults.Audio.PLAYBACK_FADE_IN_DURATION.getPath(), migratedValue);
        }
        values.put(MusicConfigDefaults.Audio.PLAYBACK_FADE_IN_MIGRATED.getPath(), Boolean.TRUE);
        try {
            yaml.persistLoadedValues(values);
        } catch (RuntimeException failure) {
            LOGGER.warn(
                    "Could not save {}; using the migrated fade-in duration for this session",
                    MusicConfigDefaults.Audio.PLAYBACK_FADE_IN_MIGRATED.getPath());
        }
    }

    private static Object readRaw(IConfigurationManager config) {
        return readPath(config, MusicConfigDefaults.Audio.PLAYBACK_FADE_IN_DURATION.getPath());
    }

    private static Object readPath(IConfigurationManager config, String path) {
        try {
            if (config instanceof YamlConfigurationManager yaml) {
                return yaml.rawValue(path);
            }
            if (config.getSource() != null) {
                return config.getSource().getValue(ConfigPath.of(path, Object.class));
            }
            return config.getConfig(ConfigPath.of(path, Object.class));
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

    private static void warnInvalid(Object raw, boolean warnInvalid) {
        if (warnInvalid && INVALID_WARNED.compareAndSet(false, true)) {
            LOGGER.warn("Invalid {} value '{}'; using auto",
                    MusicConfigDefaults.Audio.PLAYBACK_FADE_IN_DURATION.getPath(), raw);
        }
    }
}
