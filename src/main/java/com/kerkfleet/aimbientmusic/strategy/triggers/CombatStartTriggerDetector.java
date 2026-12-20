package com.kerkfleet.aimbientmusic.strategy.triggers;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;

/**
 * Fires when combat changes from inactive to active. Combat end stays quiet.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class CombatStartTriggerDetector extends AbstractPropertyTriggerDetector {

    /**
     * @param configManager configuration manager
     */
    public CombatStartTriggerDetector(IConfigurationManager configManager) {
        super(configManager);
    }

    @Override
    public String getPropertyName() {
        return "inCombat";
    }

    @Override
    public TriggerType getTriggerType() {
        return TriggerType.COMBAT_START;
    }

    @Override
    protected ConfigPath<Double> probabilityPath() {
        return MusicConfigDefaults.Triggers.COMBAT_START_PROBABILITY;
    }

    @Override
    protected ConfigPath<Boolean> preemptivePath() {
        return MusicConfigDefaults.Triggers.COMBAT_START_PREEMPTIVE;
    }

    @Override
    protected boolean matches(Object previousValue, Object currentValue) {
        return Boolean.TRUE.equals(currentValue) && !Boolean.TRUE.equals(previousValue);
    }
}
