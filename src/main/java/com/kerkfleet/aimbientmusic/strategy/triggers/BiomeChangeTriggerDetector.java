package com.kerkfleet.aimbientmusic.strategy.triggers;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;

/**
 * Fires when the biome category changes.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class BiomeChangeTriggerDetector extends AbstractPropertyTriggerDetector {

    /**
     * @param configManager configuration manager
     */
    public BiomeChangeTriggerDetector(IConfigurationManager configManager) {
        super(configManager);
    }

    @Override
    public String getPropertyName() {
        return "biomeCategory";
    }

    @Override
    public TriggerType getTriggerType() {
        return TriggerType.BIOME_CHANGE;
    }

    @Override
    protected ConfigPath<Double> probabilityPath() {
        return MusicConfigDefaults.Triggers.BIOME_CHANGE_PROBABILITY;
    }

    @Override
    protected ConfigPath<Boolean> preemptivePath() {
        return MusicConfigDefaults.Triggers.BIOME_CHANGE_PREEMPTIVE;
    }

    @Override
    protected boolean matches(Object previousValue, Object currentValue) {
        return valueChanged(previousValue, currentValue);
    }
}
