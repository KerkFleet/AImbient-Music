package com.kerkfleet.aimbientmusic.configuration;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;

/**
 * Validated snapshot of the player-facing settings.
 *
 * Invalid YAML values fall back to the defaults with a warning. Retired keys
 * are ignored here and logged once at debug. Generation Frequency is stored
 * only; this class never requests generation or spends credits.
 */
public final class PlayerSettings {

    private static final Logger LOGGER = LogManager.getLogger(PlayerSettings.class);

    static final int DEFAULT_GENERATION_FREQUENCY = 100;
    static final int MIN_GENERATION_FREQUENCY = 0;
    static final int MAX_GENERATION_FREQUENCY = 100;
    static final int GENERATION_SCREEN_STEP = 25;
    static final boolean DEFAULT_ENABLED = true;
    static final String DEFAULT_COMBAT_INTENSITY = "normal";
    private static final List<String> COMBAT_INTENSITY_VALUES = List.of("low", "normal", "high");
    private static final ConfigPath<Object> ENABLED_RAW = ConfigPath.of(
            MusicConfigDefaults.Player.ENABLED.getPath(), Object.class);
    private static final ConfigPath<Object> COMBAT_INTENSITY_RAW = ConfigPath.of(
            MusicConfigDefaults.Player.COMBAT_INTENSITY.getPath(), Object.class);

    private static final List<String> OLD_PIPELINE_KEYS = List.of(
            "music_system.algorithm.pipeline.enabled_stages",
            "music_system.strategies.probability.type",
            "music_system.strategies.track_selection.generation.new_generation_probability",
            "music_system.player_settings.interruption_style");

    private static final AtomicBoolean OLD_PIPELINE_KEYS_LOGGED = new AtomicBoolean(false);
    private static final AtomicBoolean INVALID_COMBAT_INTENSITY_WARNED = new AtomicBoolean(false);

    private final boolean enabled;
    private final MusicFrequency musicFrequency;
    private final TrackLengthPreference trackLength;
    private final int generationFrequency;
    private final String combatIntensity;

    private PlayerSettings(boolean enabled, MusicFrequency musicFrequency, TrackLengthPreference trackLength,
            int generationFrequency, String combatIntensity) {
        this.enabled = enabled;
        this.musicFrequency = musicFrequency;
        this.trackLength = trackLength;
        this.generationFrequency = generationFrequency;
        this.combatIntensity = combatIntensity;
    }

    /**
     * Defaults: enabled, Balanced, Dynamic, Generation Frequency 100%, and
     * Combat Intensity normal.
     *
     * @return default player settings
     */
    public static PlayerSettings defaults() {
        return new PlayerSettings(
                DEFAULT_ENABLED,
                MusicFrequency.BALANCED,
                TrackLengthPreference.DYNAMIC,
                DEFAULT_GENERATION_FREQUENCY,
                DEFAULT_COMBAT_INTENSITY);
    }

    /**
     * Loads player settings from YAML. Missing or invalid values use defaults.
     *
     * @param config configuration manager, may be null
     * @return validated settings
     */
    public static PlayerSettings load(IConfigurationManager config) {
        if (config == null) {
            return defaults();
        }
        logOldPipelineKeysOnce(config);
        return new PlayerSettings(
                readEnabled(config),
                readMusicFrequency(config),
                readTrackLength(config),
                readGenerationFrequency(config),
                readCombatIntensity(config));
    }

    /**
     * Retired YAML keys ignored while loading player settings.
     *
     * @return keys that log at most once at debug
     */
    static List<String> ignoredLegacyKeys() {
        return OLD_PIPELINE_KEYS;
    }

    /**
     * Whether AImbient Music is on. Missing or invalid YAML means on.
     *
     * @return true when playback, selection, and generation may run
     */
    public boolean enabled() {
        return enabled;
    }

    public MusicFrequency musicFrequency() {
        return musicFrequency;
    }

    public TrackLengthPreference trackLength() {
        return trackLength;
    }

    public int generationFrequency() {
        return generationFrequency;
    }

    /**
     * Combat Intensity YAML value: {@code low}, {@code normal}, or {@code high}.
     *
     * @return lowercase intensity
     */
    public String combatIntensity() {
        return combatIntensity;
    }

    /**
     * {@code 0%} is pure library reuse and never requests generation.
     *
     * @return true when Generation Frequency is greater than 0
     */
    public boolean requestsGeneration() {
        return generationFrequency > 0;
    }

    /**
     * Cycles Music Frequency and persists the new value.
     *
     * @param config configuration manager
     * @return settings after the cycle
     */
    public static PlayerSettings cycleMusicFrequency(IConfigurationManager config) {
        Objects.requireNonNull(config, "config cannot be null");
        MusicFrequency next = load(config).musicFrequency.next();
        config.updateConfig(MusicConfigDefaults.Player.MUSIC_FREQUENCY, next.yamlValue());
        return load(config);
    }

    /**
     * Cycles Track Length and persists the new value.
     *
     * @param config configuration manager
     * @return settings after the cycle
     */
    public static PlayerSettings cycleTrackLength(IConfigurationManager config) {
        Objects.requireNonNull(config, "config cannot be null");
        TrackLengthPreference next = load(config).trackLength.next();
        config.updateConfig(MusicConfigDefaults.Player.TRACK_LENGTH, next.yamlValue());
        return load(config);
    }

    /**
     * Cycles Generation Frequency in steps of 25 and persists the new value.
     * YAML may still store any integer 0-100; the screen snaps to the next step.
     *
     * @param config configuration manager
     * @return settings after the cycle
     */
    public static PlayerSettings cycleGenerationFrequency(IConfigurationManager config) {
        Objects.requireNonNull(config, "config cannot be null");
        int next = nextGenerationScreenStep(load(config).generationFrequency);
        config.updateConfig(MusicConfigDefaults.Player.GENERATION_FREQUENCY, next);
        return load(config);
    }

    /**
     * Cycles Combat Intensity and persists the new value.
     *
     * @param config configuration manager
     * @return settings after the cycle
     */
    public static PlayerSettings cycleCombatIntensity(IConfigurationManager config) {
        Objects.requireNonNull(config, "config cannot be null");
        String next = nextCombatIntensity(load(config).combatIntensity);
        config.updateConfig(MusicConfigDefaults.Player.COMBAT_INTENSITY, next);
        return load(config);
    }

    /**
     * Persists {@code music_system.player_settings.enabled} through {@code updateConfig}.
     *
     * @param config  configuration manager
     * @param enabled true to turn AImbient Music on
     * @return settings after the write
     */
    public static PlayerSettings writeEnabled(IConfigurationManager config, boolean enabled) {
        Objects.requireNonNull(config, "config cannot be null");
        config.updateConfig(MusicConfigDefaults.Player.ENABLED, enabled);
        return load(config);
    }

    static int nextGenerationScreenStep(int current) {
        int stepped = ((current / GENERATION_SCREEN_STEP) + 1) * GENERATION_SCREEN_STEP;
        if (stepped > MAX_GENERATION_FREQUENCY) {
            return MIN_GENERATION_FREQUENCY;
        }
        return stepped;
    }

    static void resetOldPipelineLogForTests() {
        OLD_PIPELINE_KEYS_LOGGED.set(false);
    }

    static void resetCombatIntensityWarnForTests() {
        INVALID_COMBAT_INTENSITY_WARNED.set(false);
    }

    static String nextCombatIntensity(String current) {
        int index = COMBAT_INTENSITY_VALUES.indexOf(current);
        if (index < 0) {
            return DEFAULT_COMBAT_INTENSITY;
        }
        return COMBAT_INTENSITY_VALUES.get((index + 1) % COMBAT_INTENSITY_VALUES.size());
    }

    private static boolean readEnabled(IConfigurationManager config) {
        Object raw;
        try {
            raw = config.getConfig(ENABLED_RAW);
        } catch (Exception failure) {
            LOGGER.warn("Could not read {}: {}", ENABLED_RAW.getPath(), failure.getMessage());
            return DEFAULT_ENABLED;
        }
        if (raw == null) {
            return DEFAULT_ENABLED;
        }
        if (raw instanceof Boolean flag) {
            return flag;
        }
        if (raw instanceof String text) {
            String trimmed = text.trim();
            if (AsciiText.equalsIgnoreCase("true", trimmed)) {
                return true;
            }
            if (AsciiText.equalsIgnoreCase("false", trimmed)) {
                return false;
            }
        }
        warnInvalid(MusicConfigDefaults.Player.ENABLED.getPath(), raw, DEFAULT_ENABLED);
        return DEFAULT_ENABLED;
    }

    private static MusicFrequency readMusicFrequency(IConfigurationManager config) {
        String raw = readString(config, MusicConfigDefaults.Player.MUSIC_FREQUENCY);
        return MusicFrequency.parse(raw).orElseGet(() -> {
            warnInvalid(MusicConfigDefaults.Player.MUSIC_FREQUENCY.getPath(), raw,
                    MusicFrequency.BALANCED.yamlValue());
            return MusicFrequency.BALANCED;
        });
    }

    private static TrackLengthPreference readTrackLength(IConfigurationManager config) {
        String raw = readString(config, MusicConfigDefaults.Player.TRACK_LENGTH);
        return TrackLengthPreference.parse(raw).orElseGet(() -> {
            warnInvalid(MusicConfigDefaults.Player.TRACK_LENGTH.getPath(), raw,
                    TrackLengthPreference.DYNAMIC.yamlValue());
            return TrackLengthPreference.DYNAMIC;
        });
    }

    private static int readGenerationFrequency(IConfigurationManager config) {
        Integer raw = readInteger(config, MusicConfigDefaults.Player.GENERATION_FREQUENCY);
        if (raw != null && raw >= MIN_GENERATION_FREQUENCY && raw <= MAX_GENERATION_FREQUENCY) {
            return raw;
        }
        warnInvalid(MusicConfigDefaults.Player.GENERATION_FREQUENCY.getPath(), raw,
                DEFAULT_GENERATION_FREQUENCY);
        return DEFAULT_GENERATION_FREQUENCY;
    }

    private static String readCombatIntensity(IConfigurationManager config) {
        Object raw;
        try {
            raw = config.getConfig(COMBAT_INTENSITY_RAW);
        } catch (Exception failure) {
            LOGGER.warn("Could not read {}: {}", COMBAT_INTENSITY_RAW.getPath(), failure.getMessage());
            return DEFAULT_COMBAT_INTENSITY;
        }
        if (raw == null) {
            return DEFAULT_COMBAT_INTENSITY;
        }
        String text = raw.toString().trim();
        if (text.isEmpty()) {
            return DEFAULT_COMBAT_INTENSITY;
        }
        String normalized = AsciiText.lower(text);
        if (COMBAT_INTENSITY_VALUES.contains(normalized)) {
            return normalized;
        }
        warnInvalidCombatIntensityOnce(raw);
        return DEFAULT_COMBAT_INTENSITY;
    }

    private static void warnInvalidCombatIntensityOnce(Object raw) {
        if (INVALID_COMBAT_INTENSITY_WARNED.compareAndSet(false, true)) {
            warnInvalid(MusicConfigDefaults.Player.COMBAT_INTENSITY.getPath(), raw, DEFAULT_COMBAT_INTENSITY);
        }
    }

    private static String readString(IConfigurationManager config, ConfigPath<String> path) {
        try {
            return config.getConfig(path);
        } catch (Exception failure) {
            LOGGER.warn("Could not read {}: {}", path.getPath(), failure.getMessage());
            return path.getDefaultValue();
        }
    }

    private static Integer readInteger(IConfigurationManager config, ConfigPath<Integer> path) {
        try {
            Object raw = config.getConfig(path);
            if (raw == null) {
                return path.getDefaultValue();
            }
            if (raw instanceof Number number) {
                double value = number.doubleValue();
                if (value == Math.rint(value)) {
                    return (int) value;
                }
                return null;
            }
            String text = raw.toString().trim();
            if (text.endsWith("%")) {
                text = text.substring(0, text.length() - 1).trim();
            }
            return Integer.valueOf(text);
        } catch (Exception failure) {
            LOGGER.warn("Could not read {}: {}", path.getPath(), failure.getMessage());
            return null;
        }
    }

    private static void warnInvalid(String path, Object raw, Object fallback) {
        LOGGER.warn("Invalid {} value '{}'; falling back to {}", path, raw, fallback);
    }

    private static void logOldPipelineKeysOnce(IConfigurationManager config) {
        if (OLD_PIPELINE_KEYS_LOGGED.get()) {
            return;
        }
        boolean present = false;
        for (String key : OLD_PIPELINE_KEYS) {
            if (config.hasConfig(ConfigPath.of(key, Object.class))) {
                present = true;
                break;
            }
        }
        if (present && OLD_PIPELINE_KEYS_LOGGED.compareAndSet(false, true)) {
            LOGGER.debug("Old pipeline YAML keys are ignored by player settings");
        }
    }

    /**
     * Display label for a stored enum value.
     *
     * @param yamlValue lowercase YAML value
     * @return title-cased label
     */
    public static String displayLabel(String yamlValue) {
        if (yamlValue == null || yamlValue.isBlank()) {
            return "";
        }
        String trimmed = AsciiText.lower(yamlValue.trim());
        char first = trimmed.charAt(0);
        if (first >= 'a' && first <= 'z') {
            first = (char) (first - 32);
        }
        return first + trimmed.substring(1);
    }
}
