package com.kerkfleet.aimbientmusic.configuration;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.InterruptionStyle;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;

/**
 * Validated snapshot of the four player-facing settings.
 *
 * Invalid YAML values fall back to the defaults with a warning. Old pipeline
 * keys are ignored here and logged once at debug. Generation Frequency is stored
 * only; this class never requests generation or spends credits.
 */
public final class PlayerSettings {

    private static final Logger LOGGER = LogManager.getLogger(PlayerSettings.class);

    static final int DEFAULT_GENERATION_FREQUENCY = 100;
    static final int MIN_GENERATION_FREQUENCY = 0;
    static final int MAX_GENERATION_FREQUENCY = 100;
    static final int GENERATION_SCREEN_STEP = 25;

    private static final List<String> OLD_PIPELINE_KEYS = List.of(
            "music_system.algorithm.pipeline.enabled_stages",
            "music_system.strategies.probability.type",
            "music_system.strategies.track_selection.generation.new_generation_probability");

    private static final AtomicBoolean OLD_PIPELINE_KEYS_LOGGED = new AtomicBoolean(false);

    private final MusicFrequency musicFrequency;
    private final TrackLengthPreference trackLength;
    private final InterruptionStyle interruptionStyle;
    private final int generationFrequency;

    private PlayerSettings(MusicFrequency musicFrequency, TrackLengthPreference trackLength,
            InterruptionStyle interruptionStyle, int generationFrequency) {
        this.musicFrequency = musicFrequency;
        this.trackLength = trackLength;
        this.interruptionStyle = interruptionStyle;
        this.generationFrequency = generationFrequency;
    }

    /**
     * Spec defaults: Balanced, Dynamic, Balanced, and Generation Frequency 100%.
     *
     * @return default player settings
     */
    public static PlayerSettings defaults() {
        return new PlayerSettings(
                MusicFrequency.BALANCED,
                TrackLengthPreference.DYNAMIC,
                InterruptionStyle.BALANCED,
                DEFAULT_GENERATION_FREQUENCY);
    }

    /**
     * Loads the four settings from YAML. Missing or invalid values use defaults.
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
                readMusicFrequency(config),
                readTrackLength(config),
                readInterruptionStyle(config),
                readGenerationFrequency(config));
    }

    public MusicFrequency musicFrequency() {
        return musicFrequency;
    }

    public TrackLengthPreference trackLength() {
        return trackLength;
    }

    public InterruptionStyle interruptionStyle() {
        return interruptionStyle;
    }

    public int generationFrequency() {
        return generationFrequency;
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
     * Cycles Interruption Style and persists the new value.
     *
     * @param config configuration manager
     * @return settings after the cycle
     */
    public static PlayerSettings cycleInterruptionStyle(IConfigurationManager config) {
        Objects.requireNonNull(config, "config cannot be null");
        InterruptionStyle next = load(config).interruptionStyle.next();
        config.updateConfig(MusicConfigDefaults.Player.INTERRUPTION_STYLE, next.yamlValue());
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

    private static InterruptionStyle readInterruptionStyle(IConfigurationManager config) {
        String raw = readString(config, MusicConfigDefaults.Player.INTERRUPTION_STYLE);
        return InterruptionStyle.parse(raw).orElseGet(() -> {
            warnInvalid(MusicConfigDefaults.Player.INTERRUPTION_STYLE.getPath(), raw,
                    InterruptionStyle.BALANCED.yamlValue());
            return InterruptionStyle.BALANCED;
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
