package com.kerkfleet.aimbientmusic.strategy.debouncing;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.Objects;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Hysteresis debouncing strategy for continuous values near thresholds.
 * 
 * This strategy uses different thresholds for entering and exiting states
 * to prevent flickering when values hover near a boundary. It also enforces
 * a minimum duration that a state must be maintained before allowing
 * transitions.
 * 
 * Hysteresis is critical for health-based triggers:
 * - Enter critical health when the health fraction is below the enter threshold
 * - Exit critical health when the health fraction reaches the exit threshold
 * - Minimum state duration: 2.0 seconds
 * 
 * This creates a dead zone between the enter and exit thresholds where the state doesn't change,
 * preventing rapid enter/exit cycles when health fluctuates near the threshold.
 * 
 * Configuration paths:
 * - strategies.debouncing.health.enter_threshold
 * - strategies.debouncing.health.exit_threshold
 * - strategies.debouncing.health.min_state_duration_seconds
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class HysteresisDebounceStrategy implements IDebounceStrategy {

    private static final Logger LOGGER = LogManager.getLogger(HysteresisDebounceStrategy.class);

    // Properties this strategy can handle
    private static final Set<String> SUPPORTED_PROPERTIES = Set.of(
            "healthLevel");

    // Configuration manager
    private final IConfigurationManager configManager;

    // State tracking
    private boolean inCriticalHealthState;
    private long lastHealthStateChangeTime;

    /**
     * Creates a new HysteresisDebounceStrategy.
     * 
     * @param configManager configuration manager for accessing hysteresis settings
     */
    public HysteresisDebounceStrategy(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.inCriticalHealthState = false;
        this.lastHealthStateChangeTime = 0;
    }

    @Override
    public boolean shouldAllow(String propertyName, IGameContext oldContext, IGameContext newContext,
            long currentTimeMillis) {
        if (!canHandle(propertyName)) {
            LOGGER.warn("HysteresisDebounceStrategy cannot handle property: {}", propertyName);
            return true;
        }

        if (DebounceSettings.isExplicitlyDisabled(configManager, propertyName)) {
            LOGGER.debug("{} debouncing disabled, allowing change", propertyName);
            return true;
        }

        if (oldContext == null) {
            // First context - allow and set initial state
            updateHealthState(newContext, currentTimeMillis);
            LOGGER.debug("First context for health, initial state: {}", inCriticalHealthState ? "critical" : "normal");
            return true;
        }

        String healthLevel = newContext.getHealthLevel();
        double enterThreshold = DebounceSettings.seconds(configManager,
                MusicConfigDefaults.Debouncing.HEALTH_ENTER_THRESHOLD, 0.30);
        double exitThreshold = DebounceSettings.seconds(configManager,
                MusicConfigDefaults.Debouncing.HEALTH_EXIT_THRESHOLD, 0.60);

        // Movement that does not cross a threshold is not a suppressed sample.
        // Callers can advance the baseline. The band between enter and exit
        // stays critical, and that sample must be retried rather than forgotten.
        if (!inCriticalHealthState && !isBelowEnter(newContext, enterThreshold)) {
            LOGGER.debug("Health change is outside the critical band (level={}, fraction={}, enter={})",
                    healthLevel, newContext.getHealthFraction(), enterThreshold);
            return true;
        }
        if (inCriticalHealthState && !isAtOrAboveExit(newContext, exitThreshold)) {
            LOGGER.debug("Health change is inside the hysteresis band (level={}, fraction={}, enter={}, exit={})",
                    healthLevel, newContext.getHealthFraction(), enterThreshold, exitThreshold);
            return false;
        }

        boolean enteredCritical = !inCriticalHealthState;

        // Check minimum state duration
        double minStateDurationSeconds = DebounceSettings.seconds(configManager,
                MusicConfigDefaults.Debouncing.HEALTH_MIN_STATE_DURATION_SECONDS, 2.0);
        double timeSinceLastChange = (currentTimeMillis - lastHealthStateChangeTime) / 1000.0;

        if (timeSinceLastChange < minStateDurationSeconds) {
            LOGGER.debug("Health change debounced ({}s since last change, minimum={}s)",
                    String.format("%.2f", timeSinceLastChange), minStateDurationSeconds);
            return false;
        }

        inCriticalHealthState = enteredCritical;
        lastHealthStateChangeTime = currentTimeMillis;
        LOGGER.debug("{} critical health state: {}", enteredCritical ? "Entering" : "Exiting", healthLevel);
        return true;
    }

    /**
     * Critical health starts strictly below the enter threshold.
     * A numeric fraction wins. Label stand-ins apply only when the sample
     * has no fraction, so older callers that pass a label still resolve.
     */
    private static boolean isBelowEnter(IGameContext context, double enterThreshold) {
        Double fraction = finiteFraction(context);
        if (fraction != null) {
            return fraction < enterThreshold;
        }
        return fractionFor(context.getHealthLevel()) <= enterThreshold;
    }

    /**
     * Recovery starts at the exit threshold. Half health is still inside the
     * latched band when the exit is 60 percent.
     */
    private static boolean isAtOrAboveExit(IGameContext context, double exitThreshold) {
        Double fraction = finiteFraction(context);
        if (fraction != null) {
            return fraction >= exitThreshold;
        }
        return fractionFor(context.getHealthLevel()) >= exitThreshold;
    }

    private static Double finiteFraction(IGameContext context) {
        if (context == null) {
            return null;
        }
        Double fraction = context.getHealthFraction();
        if (fraction == null || fraction.isNaN() || fraction.isInfinite()) {
            return null;
        }
        return fraction;
    }

    /**
     * Representative fraction for a health label when no numeric sample exists.
     * Critical is below every configured enter threshold in range. Low sits
     * between 30% and 50%. Medium is about 60%. High and the test label
     * "normal" are fully recovered.
     */
    private static double fractionFor(String healthLevel) {
        if (healthLevel == null) {
            return 1.0d;
        }
        switch (AsciiText.lower(healthLevel.trim())) {
            case "critical":
                return 0.0d;
            case "low":
                return 0.40d;
            case "medium":
                return 0.60d;
            case "high":
            case "normal":
                return 1.0d;
            default:
                return 1.0d;
        }
    }

    @Override
    public void reset() {
        inCriticalHealthState = false;
        lastHealthStateChangeTime = 0;
        LOGGER.info("HysteresisDebounceStrategy state reset");
    }

    @Override
    public String getStrategyName() {
        return "HysteresisDebounceStrategy";
    }

    @Override
    public String getDescription() {
        return "Prevents flickering near thresholds using different enter/exit thresholds and minimum state duration";
    }

    @Override
    public boolean canHandle(String propertyName) {
        return SUPPORTED_PROPERTIES.contains(propertyName);
    }

    /**
     * Updates the health state tracking based on current context.
     * 
     * @param context           current game context
     * @param currentTimeMillis current system time
     */
    private void updateHealthState(IGameContext context, long currentTimeMillis) {
        double enterThreshold = DebounceSettings.seconds(configManager,
                MusicConfigDefaults.Debouncing.HEALTH_ENTER_THRESHOLD, 0.30);
        inCriticalHealthState = isBelowEnter(context, enterThreshold);
        lastHealthStateChangeTime = currentTimeMillis;
    }

    /**
     * Gets the current critical health state.
     * Useful for testing and debugging.
     * 
     * @return true if currently in critical health state
     */
    public boolean isInCriticalHealthState() {
        return inCriticalHealthState;
    }

    /**
     * Gets the time of the last health state change.
     * Useful for testing and debugging.
     * 
     * @return timestamp of last state change in milliseconds
     */
    public long getLastHealthStateChangeTime() {
        return lastHealthStateChangeTime;
    }
}
