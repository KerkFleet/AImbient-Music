package com.kerkfleet.aimbientmusic.strategy.triggers;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.ITrigger;

/**
 * Runs every property detector and keeps the highest-priority trigger.
 *
 * Built from {@link IConfigurationManager} so wiring can construct one
 * composite and pass it to {@code TriggerDetectionStage}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class CompositeTriggerDetector {

    private final List<ITriggerDetector> detectors;
    private final Map<String, ITriggerDetector> detectorsByProperty;

    /**
     * Creates the nine standard detectors.
     *
     * @param configManager configuration manager used by every detector
     */
    public CompositeTriggerDetector(IConfigurationManager configManager) {
        Objects.requireNonNull(configManager, "configManager cannot be null");

        List<ITriggerDetector> created = new ArrayList<>();
        created.add(new BossProximityTriggerDetector(configManager));
        created.add(new CombatStartTriggerDetector(configManager));
        created.add(new CriticalHealthTriggerDetector(configManager));
        created.add(new DimensionChangeTriggerDetector(configManager));
        created.add(new StructureDiscoveryTriggerDetector(configManager));
        created.add(new BiomeChangeTriggerDetector(configManager));
        created.add(new HeightChangeTriggerDetector(configManager));
        created.add(new WeatherChangeTriggerDetector(configManager));
        created.add(new TimeChangeTriggerDetector(configManager));
        this.detectors = Collections.unmodifiableList(created);

        Map<String, ITriggerDetector> byProperty = new LinkedHashMap<>();
        for (ITriggerDetector detector : created) {
            byProperty.put(detector.getPropertyName(), detector);
        }
        this.detectorsByProperty = Collections.unmodifiableMap(byProperty);
    }

    /**
     * Selects the highest-priority trigger among the supplied changes.
     *
     * Equal priorities keep the trigger found first. A quiet detector
     * (exit, non-major time, or non-positive probability) is skipped.
     *
     * @param changes filtered property changes, possibly empty
     * @return the winning trigger, or empty when nothing fires
     */
    public Optional<ITrigger> selectHighestPriority(Collection<ObservedChange> changes) {
        if (changes == null || changes.isEmpty()) {
            return Optional.empty();
        }

        ITrigger best = null;
        for (ObservedChange change : changes) {
            if (change == null) {
                continue;
            }
            ITriggerDetector detector = detectorsByProperty.get(change.getPropertyName());
            if (detector == null) {
                continue;
            }
            Optional<ITrigger> detected = detector.detect(change.getPreviousValue(), change.getCurrentValue());
            if (detected.isEmpty()) {
                continue;
            }
            ITrigger candidate = detected.get();
            if (best == null || candidate.getPriority() > best.getPriority()) {
                best = candidate;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * @return the nine detectors in registration order
     */
    public List<ITriggerDetector> getDetectors() {
        return detectors;
    }
}
