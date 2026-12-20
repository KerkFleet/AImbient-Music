package com.kerkfleet.aimbientmusic.strategy.triggers;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;

/**
 * Fires when the weather value changes.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class WeatherChangeTriggerDetector extends AbstractPropertyTriggerDetector {

    /**
     * @param configManager configuration manager
     */
    public WeatherChangeTriggerDetector(IConfigurationManager configManager) {
        super(configManager);
    }

    @Override
    public String getPropertyName() {
        return "weather";
    }

    @Override
    public TriggerType getTriggerType() {
        return TriggerType.WEATHER_CHANGE;
    }

    @Override
    protected ConfigPath<Double> probabilityPath() {
        return MusicConfigDefaults.Triggers.WEATHER_CHANGE_PROBABILITY;
    }

    @Override
    protected ConfigPath<Boolean> preemptivePath() {
        return MusicConfigDefaults.Triggers.WEATHER_CHANGE_PREEMPTIVE;
    }

    @Override
    protected boolean matches(Object previousValue, Object currentValue) {
        return valueChanged(previousValue, currentValue);
    }
}
