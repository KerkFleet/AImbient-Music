package com.kerkfleet.aimbientmusic.strategy.probability;

import java.util.Objects;
import java.util.function.DoubleSupplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;

/**
 * Playback rolls that scale with recent activity and time since the last play.
 *
 * The new-versus-reuse roll is intentionally not scaled. Generation frequency
 * is the configured slider alone.
 *
 * Quiet probabilities ({@code <= 0} or {@code NaN}) fail before the minimum
 * floor is applied, so a disabled trigger stays disabled. A base of {@code 1}
 * always plays and is not reduced by recent activity.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class AdaptiveProbabilityStrategy implements IProbabilityStrategy {

    private static final Logger LOGGER = LogManager.getLogger(AdaptiveProbabilityStrategy.class);

    private final IConfigurationManager configManager;
    private final DoubleSupplier randomUnit;

    /**
     * Creates a strategy that draws from {@link Math#random()}.
     *
     * @param configManager configuration manager for probability multipliers
     */
    public AdaptiveProbabilityStrategy(IConfigurationManager configManager) {
        this(configManager, Math::random);
    }

    /**
     * Creates a strategy with an injected unit-interval draw.
     *
     * The supplier should return values in {@code [0, 1)}. It is not called
     * for quiet or certain probabilities.
     *
     * @param configManager configuration manager for probability multipliers
     * @param randomUnit    source of the next draw
     */
    public AdaptiveProbabilityStrategy(IConfigurationManager configManager, DoubleSupplier randomUnit) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.randomUnit = Objects.requireNonNull(randomUnit, "randomUnit cannot be null");
    }

    @Override
    public boolean rollForPlayback(double triggerProbability) {
        return rollForPlayback(triggerProbability, ProbabilityContext.none());
    }

    @Override
    public synchronized boolean rollForPlayback(double triggerProbability, ProbabilityContext context) {
        double chance = adjust(triggerProbability, context);
        boolean play = draw(chance);
        LOGGER.debug("Playback roll base={} chance={} play={}", triggerProbability, chance, play);
        return play;
    }

    @Override
    public synchronized boolean rollForNewGeneration(double newGenerationProbability) {
        double chance = unitInterval(newGenerationProbability);
        boolean generate = draw(chance);
        LOGGER.debug("New-track roll chance={} generate={}", chance, generate);
        return generate;
    }

    @Override
    public String getStrategyName() {
        return "adaptive";
    }

    /**
     * Applies the configured floor, recent-activity multiplier, and idle-time
     * bonus. The result stays inside {@code [0, 1]}.
     *
     * @param base    trigger probability before adjustment
     * @param context adjustment inputs, or null for none
     * @return chance actually compared to the draw
     */
    double adjust(double base, ProbabilityContext context) {
        if (Double.isNaN(base) || base <= 0.0) {
            return 0.0;
        }
        if (base >= 1.0) {
            return 1.0;
        }

        ProbabilityContext inputs = context == null ? ProbabilityContext.none() : context;
        double multiplier = 1.0;
        if (inputs.hasRecentActivity()) {
            double recent = read(MusicConfigDefaults.Probability.BASE_RECENT_ACTIVITY,
                    MusicConfigDefaults.Probability.BASE_RECENT_ACTIVITY.getDefaultValue());
            if (recent > 0.0) {
                multiplier *= recent;
            }
        }

        double minutes = inputs.getMinutesSinceLastPlay();
        if (Double.isNaN(minutes) || minutes < 0.0) {
            minutes = 0.0;
        }
        int threshold = readInt(MusicConfigDefaults.Probability.TIME_BONUS_THRESHOLD_MINUTES,
                MusicConfigDefaults.Probability.TIME_BONUS_THRESHOLD_MINUTES.getDefaultValue());
        double maxBonus = positive(read(MusicConfigDefaults.Probability.BASE_MAX_BONUS,
                MusicConfigDefaults.Probability.BASE_MAX_BONUS.getDefaultValue()), 2.0);
        if (minutes >= threshold) {
            double timeBonus = read(MusicConfigDefaults.Probability.BASE_TIME_BONUS,
                    MusicConfigDefaults.Probability.BASE_TIME_BONUS.getDefaultValue());
            double perMinute = read(MusicConfigDefaults.Probability.TIME_BONUS_PER_MINUTE,
                    MusicConfigDefaults.Probability.TIME_BONUS_PER_MINUTE.getDefaultValue());
            double overtime = minutes - threshold;
            double timeFactor = timeBonus + (overtime * perMinute);
            if (timeFactor < 0.0) {
                timeFactor = 0.0;
            }
            multiplier *= Math.min(timeFactor, maxBonus);
        }
        if (multiplier > maxBonus) {
            multiplier = maxBonus;
        }

        double adjusted = base * multiplier;
        double floor = read(MusicConfigDefaults.Probability.BASE_MIN_PROBABILITY,
                MusicConfigDefaults.Probability.BASE_MIN_PROBABILITY.getDefaultValue());
        if (Double.isNaN(floor) || floor < 0.0) {
            floor = 0.0;
        }
        if (adjusted < floor) {
            adjusted = floor;
        }
        if (adjusted > 1.0) {
            adjusted = 1.0;
        }
        return adjusted;
    }

    private boolean draw(double chance) {
        if (chance >= 1.0) {
            return true;
        }
        if (chance <= 0.0) {
            return false;
        }
        return randomUnit.getAsDouble() < chance;
    }

    private static double unitInterval(double probability) {
        if (Double.isNaN(probability) || probability <= 0.0) {
            return 0.0;
        }
        if (probability >= 1.0) {
            return 1.0;
        }
        return probability;
    }

    private static double positive(double value, double fallback) {
        if (Double.isNaN(value) || value <= 0.0) {
            return fallback;
        }
        return value;
    }

    private double read(ConfigPath<Double> path, Double fallback) {
        try {
            Double value = configManager.getConfig(path);
            if (value != null && !value.isNaN()) {
                return value;
            }
        } catch (RuntimeException ex) {
            LOGGER.debug("Config {} unavailable, using default: {}", path.getPath(), ex.getMessage());
        }
        if (fallback != null && !fallback.isNaN()) {
            return fallback;
        }
        return 0.0;
    }

    private int readInt(ConfigPath<Integer> path, Integer fallback) {
        try {
            Integer value = configManager.getConfig(path);
            if (value != null) {
                return value;
            }
        } catch (RuntimeException ex) {
            LOGGER.debug("Config {} unavailable, using default: {}", path.getPath(), ex.getMessage());
        }
        return fallback != null ? fallback : 0;
    }
}
