package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.List;
import java.util.Objects;

/**
 * Result of one {@link ContextStabilizer#tick(ContextSnapshot)} call.
 *
 * {@code settled} is always a snapshot that was actually observed.
 *
 * @param settled                   last committed real snapshot
 * @param triggers                  triggers that settled on this tick
 * @param inCombat                  gated combat state after this tick
 * @param nearBoss                  debounced boss state after this tick
 * @param structureTriggersEnabled  false when structure data is missing
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record StabilizerTick(
        ContextSnapshot settled,
        List<StabilizedTrigger> triggers,
        boolean inCombat,
        boolean nearBoss,
        boolean structureTriggersEnabled) {

    /**
     * Copies the trigger list so callers cannot mutate the result.
     */
    public StabilizerTick {
        Objects.requireNonNull(settled, "settled cannot be null");
        triggers = triggers == null ? List.of() : List.copyOf(triggers);
    }
}
