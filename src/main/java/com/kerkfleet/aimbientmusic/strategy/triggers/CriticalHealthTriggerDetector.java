package com.kerkfleet.aimbientmusic.strategy.triggers;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;

/**
 * Fires when health enters the critical band. Recovery stays quiet.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class CriticalHealthTriggerDetector extends AbstractPropertyTriggerDetector {

    /**
     * @param configManager configuration manager
     */
    public CriticalHealthTriggerDetector(IConfigurationManager configManager) {
        super(configManager);
    }

    @Override
    public String getPropertyName() {
        return "healthLevel";
    }

    @Override
    public TriggerType getTriggerType() {
        return TriggerType.CRITICAL_HEALTH;
    }

    @Override
    protected ConfigPath<Double> probabilityPath() {
        return MusicConfigDefaults.Triggers.CRITICAL_HEALTH_PROBABILITY;
    }

    @Override
    protected ConfigPath<Boolean> preemptivePath() {
        return MusicConfigDefaults.Triggers.CRITICAL_HEALTH_PREEMPTIVE;
    }

    @Override
    protected boolean matches(Object previousValue, Object currentValue) {
        return isCritical(currentValue) && !isCritical(previousValue);
    }
}
