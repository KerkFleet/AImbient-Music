package com.kerkfleet.aimbientmusic.strategy.cooldown;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;

/**
 * Cooldown strategy that rolls a minute range and then applies adaptive multipliers.
 *
 * Frequency selects the configured range (rare, normal, or frequent). An empty
 * range records a zero-length window. A reversed min/max is swapped. High
 * activity multiplies the roll by the activity reduction. Three or more plays
 * inside the base-duration window multiply it by the saturation increase.
 * The result is capped by the configured maximum multiplier.
 *
 * A successful play stores its window only in {@link #recordSuccessfulPlay(long, boolean)}.
 * {@link #recordGenerationFailure(long)} stores a short failure window and does
 * not add a play to the saturation history.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class AdaptiveCooldownStrategy implements ICooldownStrategy {

    private static final Logger LOGGER = LogManager.getLogger(AdaptiveCooldownStrategy.class);

    /** Milliseconds in one configured minute. */
    static final long MILLIS_PER_MINUTE = 60_000L;

    /**
     * Plays inside the base-duration window that count as saturation,
     * including the play being recorded.
     */
    static final int SATURATION_PLAY_COUNT = 3;

    private final IConfigurationManager configManager;
    private final Random random;
    private final List<Long> playTimes = new ArrayList<>();

    private Long windowEndsAtMillis;

    /**
     * Creates a strategy that draws cooldown rolls from a new random source.
     *
     * @param configManager configuration manager for cooldown ranges and multipliers
     */
    public AdaptiveCooldownStrategy(IConfigurationManager configManager) {
        this(configManager, new Random());
    }

    /**
     * Creates a strategy with an injected random source so tests can fix the roll.
     *
     * @param configManager configuration manager for cooldown ranges and multipliers
     * @param random        source for the inclusive minute roll
     */
    public AdaptiveCooldownStrategy(IConfigurationManager configManager, Random random) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.random = Objects.requireNonNull(random, "random cannot be null");
    }

    @Override
    public synchronized boolean isCooldownComplete(long currentTimeMillis) {
        return getRemainingMillis(currentTimeMillis) == 0L;
    }

    @Override
    public synchronized long getRemainingMillis(long currentTimeMillis) {
        if (windowEndsAtMillis == null || currentTimeMillis >= windowEndsAtMillis) {
            return 0L;
        }
        return windowEndsAtMillis - currentTimeMillis;
    }

    @Override
    public synchronized void recordSuccessfulPlay(long currentTimeMillis, boolean highActivity) {
        CooldownFrequency frequency = currentFrequency();
        int[] bounds = resolveBounds(frequency);
        int rolledMinutes = rollMinutes(bounds[0], bounds[1]);
        double multiplier = multiplier(currentTimeMillis, highActivity);
        long durationMillis = Math.round(rolledMinutes * multiplier * MILLIS_PER_MINUTE);
        if (durationMillis < 0L) {
            durationMillis = 0L;
        }

        windowEndsAtMillis = currentTimeMillis + durationMillis;
        LOGGER.debug(
                "Recorded cooldown window: frequency={} range={}-{} minutes, rolled={}, "
                        + "highActivity={}, multiplier={}, durationMs={}, endsAt={}",
                frequency.getConfigKey(),
                bounds[0],
                bounds[1],
                rolledMinutes,
                highActivity,
                multiplier,
                durationMillis,
                windowEndsAtMillis);
    }

    @Override
    public synchronized void recordGenerationFailure(long currentTimeMillis) {
        long seconds = failureCooldownSeconds();
        long durationMillis = seconds * 1000L;
        if (durationMillis < 0L) {
            durationMillis = 0L;
        }
        long failureEndsAt = currentTimeMillis + durationMillis;
        if (windowEndsAtMillis == null || windowEndsAtMillis <= currentTimeMillis
                || failureEndsAt > windowEndsAtMillis) {
            windowEndsAtMillis = failureEndsAt;
        }
        LOGGER.debug("Recorded failure cooldown: seconds={}, endsAt={}",
                Long.valueOf(seconds), windowEndsAtMillis);
    }

    @Override
    public synchronized void reset() {
        windowEndsAtMillis = null;
        playTimes.clear();
        LOGGER.debug("Adaptive cooldown state reset");
    }

    @Override
    public String getStrategyName() {
        return "AdaptiveCooldownStrategy";
    }

    @Override
    public String getDescription() {
        return "Rolls a frequency range in minutes and adjusts it for activity and recent plays";
    }

    /**
     * Gets the frequency currently selected in configuration.
     *
     * @return configured frequency, or normal when the setting is missing or unknown
     */
    public CooldownFrequency getFrequency() {
        return currentFrequency();
    }

    private long failureCooldownSeconds() {
        Integer configured = read(MusicConfigDefaults.Cooldown.FAILURE_COOLDOWN_SECONDS);
        if (configured == null) {
            return 60L;
        }
        if (configured.longValue() < 0L) {
            return 0L;
        }
        return configured.longValue();
    }

    private CooldownFrequency currentFrequency() {
        String setting = read(MusicConfigDefaults.Cooldown.FREQUENCY_SETTING);
        return CooldownFrequency.fromSetting(setting);
    }

    private int[] resolveBounds(CooldownFrequency frequency) {
        List<Integer> configured = read(rangePath(frequency));
        return boundsOf(configured);
    }

    private static ConfigPath<List<Integer>> rangePath(CooldownFrequency frequency) {
        switch (frequency) {
            case RARE:
                return MusicConfigDefaults.Cooldown.FREQUENCY_RARE;
            case FREQUENT:
                return MusicConfigDefaults.Cooldown.FREQUENCY_FREQUENT;
            case NORMAL:
            default:
                return MusicConfigDefaults.Cooldown.FREQUENCY_NORMAL;
        }
    }

    /**
     * Turns a configured {@code [min, max]} list into inclusive minute bounds.
     * An empty list or a list with no numbers is a zero-length window.
     * One number is used for both ends. Reversed ends are swapped.
     * Negative numbers are clamped to zero.
     */
    private int[] boundsOf(List<Integer> configured) {
        if (configured == null || configured.isEmpty()) {
            LOGGER.warn("Cooldown range is empty; recording a zero-length window");
            return new int[] {0, 0};
        }

        Integer first = null;
        Integer second = null;
        for (Integer value : configured) {
            if (value == null) {
                continue;
            }
            if (first == null) {
                first = value;
            } else {
                second = value;
                break;
            }
        }

        if (first == null) {
            LOGGER.warn("Cooldown range has no numeric bounds; recording a zero-length window");
            return new int[] {0, 0};
        }

        int low = Math.max(0, first);
        int high = second == null ? low : Math.max(0, second);
        if (low > high) {
            LOGGER.debug("Cooldown range {}-{} is reversed; swapping", low, high);
            int swap = low;
            low = high;
            high = swap;
        }
        return new int[] {low, high};
    }

    private int rollMinutes(int minMinutes, int maxMinutes) {
        int span = maxMinutes - minMinutes + 1;
        if (span <= 1) {
            return minMinutes;
        }
        return minMinutes + random.nextInt(span);
    }

    private double multiplier(long currentTimeMillis, boolean highActivity) {
        int baseMinutes = read(MusicConfigDefaults.Cooldown.BASE_DURATION_MINUTES);
        if (baseMinutes < 0) {
            baseMinutes = 0;
        }
        long saturationWindowMillis = baseMinutes * MILLIS_PER_MINUTE;
        long cutoff = currentTimeMillis - saturationWindowMillis;
        playTimes.removeIf(time -> time < cutoff);
        playTimes.add(currentTimeMillis);

        double multiplier = 1.0d;
        if (highActivity) {
            multiplier *= saneFactor(read(MusicConfigDefaults.Cooldown.ADAPTIVE_ACTIVITY_REDUCTION));
        }
        if (playTimes.size() >= SATURATION_PLAY_COUNT) {
            multiplier *= saneFactor(read(MusicConfigDefaults.Cooldown.ADAPTIVE_SATURATION_INCREASE));
        }

        double cap = saneFactor(read(MusicConfigDefaults.Cooldown.ADAPTIVE_MAX_MULTIPLIER));
        if (multiplier > cap) {
            multiplier = cap;
        }
        if (multiplier < 0.0d) {
            multiplier = 0.0d;
        }
        return multiplier;
    }

    private static double saneFactor(Double value) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            return 1.0d;
        }
        return Math.max(0.0d, value);
    }

    private <T> T read(ConfigPath<T> path) {
        try {
            T value = configManager.getConfig(path);
            if (value != null) {
                return value;
            }
        } catch (RuntimeException ex) {
            LOGGER.warn("Cooldown config {} unreadable, using default: {}", path.getPath(), ex.getMessage());
        }
        return path.getDefaultValue();
    }
}
