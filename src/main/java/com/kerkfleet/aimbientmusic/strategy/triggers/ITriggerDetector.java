package com.kerkfleet.aimbientmusic.strategy.triggers;

import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.models.ITrigger;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;

/**
 * Detects one kind of context trigger from a single property change.
 *
 * Detectors stay quiet on exits, on non-major time steps, and when the
 * configured probability is not a positive finite number.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface ITriggerDetector {

    /**
     * Context property this detector watches, matching comparator keys.
     *
     * @return property name such as {@code nearBoss} or {@code timeOfDay}
     */
    String getPropertyName();

    /**
     * Trigger type this detector can emit.
     *
     * @return trigger type
     */
    TriggerType getTriggerType();

    /**
     * Evaluates one filtered change.
     *
     * @param previousValue value before the change, or null
     * @param currentValue  value after the change, or null
     * @return a trigger when the change should start music evaluation
     */
    Optional<ITrigger> detect(Object previousValue, Object currentValue);
}
