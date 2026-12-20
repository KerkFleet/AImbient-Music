package com.kerkfleet.aimbientmusic.strategy.triggers;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.Set;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;

/**
 * Fires only on major time boundaries.
 *
 * Major pairs are day to dusk, dusk to night, and night to dawn. Sleep skips
 * day to night and dusk to dawn are major as well. Dawn to day is not.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class TimeChangeTriggerDetector extends AbstractPropertyTriggerDetector {

    private static final Set<String> MAJOR_BOUNDARIES = Set.of(
            "day->dusk",
            "dusk->night",
            "night->dawn",
            "day->night",
            "dusk->dawn");

    /**
     * @param configManager configuration manager
     */
    public TimeChangeTriggerDetector(IConfigurationManager configManager) {
        super(configManager);
    }

    @Override
    public String getPropertyName() {
        return "timeOfDay";
    }

    @Override
    public TriggerType getTriggerType() {
        return TriggerType.TIME_CHANGE;
    }

    @Override
    protected ConfigPath<Double> probabilityPath() {
        return MusicConfigDefaults.Triggers.TIME_CHANGE_PROBABILITY;
    }

    @Override
    protected ConfigPath<Boolean> preemptivePath() {
        return MusicConfigDefaults.Triggers.TIME_CHANGE_PREEMPTIVE;
    }

    @Override
    protected boolean matches(Object previousValue, Object currentValue) {
        String boundary = label(previousValue) + "->" + label(currentValue);
        return MAJOR_BOUNDARIES.contains(boundary);
    }

    private static String label(Object value) {
        if (value == null) {
            return "";
        }
        return AsciiText.lower(String.valueOf(value).trim());
    }
}
