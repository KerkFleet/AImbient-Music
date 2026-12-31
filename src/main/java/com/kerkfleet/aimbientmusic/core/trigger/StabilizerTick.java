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
 * @param combatMusicReady          true when combat music may start or continue
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record StabilizerTick(
        ContextSnapshot settled,
        List<StabilizedTrigger> triggers,
        boolean inCombat,
        boolean nearBoss,
        boolean structureTriggersEnabled,
        boolean combatMusicReady) {

    /**
     * Copies the trigger list so callers cannot mutate the result.
     */
    public StabilizerTick {
        Objects.requireNonNull(settled, "settled cannot be null");
        triggers = triggers == null ? List.of() : List.copyOf(triggers);
    }

    /**
     * Builds a tick with combat music following combat state.
     *
     * @param settled                  last committed snapshot
     * @param triggers                 settled triggers
     * @param inCombat                 combat state
     * @param nearBoss                 boss state
     * @param structureTriggersEnabled structure triggers
     */
    public StabilizerTick(
            ContextSnapshot settled,
            List<StabilizedTrigger> triggers,
            boolean inCombat,
            boolean nearBoss,
            boolean structureTriggersEnabled) {
        this(settled, triggers, inCombat, nearBoss, structureTriggersEnabled, inCombat);
    }
}
