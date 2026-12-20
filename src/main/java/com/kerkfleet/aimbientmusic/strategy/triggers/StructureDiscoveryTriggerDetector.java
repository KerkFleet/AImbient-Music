package com.kerkfleet.aimbientmusic.strategy.triggers;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;

/**
 * Fires when a structure id appears from an empty value. Leaving stays quiet.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class StructureDiscoveryTriggerDetector extends AbstractPropertyTriggerDetector {

    /**
     * @param configManager configuration manager
     */
    public StructureDiscoveryTriggerDetector(IConfigurationManager configManager) {
        super(configManager);
    }

    @Override
    public String getPropertyName() {
        return "nearbyStructure";
    }

    @Override
    public TriggerType getTriggerType() {
        return TriggerType.STRUCTURE_DISCOVERY;
    }

    @Override
    protected ConfigPath<Double> probabilityPath() {
        return MusicConfigDefaults.Triggers.STRUCTURE_DISCOVERY_PROBABILITY;
    }

    @Override
    protected ConfigPath<Boolean> preemptivePath() {
        return MusicConfigDefaults.Triggers.STRUCTURE_DISCOVERY_PREEMPTIVE;
    }

    @Override
    protected boolean matches(Object previousValue, Object currentValue) {
        return isBlank(previousValue) && !isBlank(currentValue);
    }
}
