package com.kerkfleet.aimbientmusic.foundation.events;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.ITrigger;

/**
 * Event published when a significant context change is detected that might
 * trigger music playback.
 * 
 * This event is published by the TriggerDetectionStage when it identifies
 * a context change that meets the criteria for potentially starting music.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class TriggerDetectedEvent extends MusicEvent {

    private final ITrigger trigger;
    private final IGameContext currentContext;
    private final IGameContext previousContext;
    private final double triggerStrength;

    /**
     * Creates a new trigger detected event.
     * 
     * @param trigger         the detected trigger (must not be null)
     * @param currentContext  the current game context (must not be null)
     * @param previousContext the previous game context (may be null for first
     *                        context)
     * @param triggerStrength the strength/confidence of the trigger (0.0 to 1.0)
     * @throws IllegalArgumentException if trigger or currentContext is null, or
     *                                  triggerStrength is invalid
     */
    public TriggerDetectedEvent(ITrigger trigger, IGameContext currentContext,
            IGameContext previousContext, double triggerStrength) {
        super();
        if (trigger == null) {
            throw new IllegalArgumentException("Trigger cannot be null");
        }
        if (currentContext == null) {
            throw new IllegalArgumentException("Current context cannot be null");
        }
        if (triggerStrength < 0.0 || triggerStrength > 1.0) {
            throw new IllegalArgumentException("Trigger strength must be between 0.0 and 1.0");
        }

        this.trigger = trigger;
        this.currentContext = currentContext;
        this.previousContext = previousContext;
        this.triggerStrength = triggerStrength;
    }

    /**
     * Gets the detected trigger.
     * 
     * @return the trigger
     */
    public ITrigger getTrigger() {
        return trigger;
    }

    /**
     * Gets the current game context.
     * 
     * @return the current context
     */
    public IGameContext getCurrentContext() {
        return currentContext;
    }

    /**
     * Gets the previous game context.
     * 
     * @return the previous context, or null if this is the first context
     */
    public IGameContext getPreviousContext() {
        return previousContext;
    }

    /**
     * Gets the strength/confidence of the trigger.
     * 
     * @return trigger strength between 0.0 (weak) and 1.0 (strong)
     */
    public double getTriggerStrength() {
        return triggerStrength;
    }

    /**
     * Checks if this is the first context (no previous context available).
     * 
     * @return true if this is the first context evaluation
     */
    public boolean isFirstContext() {
        return previousContext == null;
    }

    @Override
    public String toString() {
        return String.format("TriggerDetectedEvent{trigger=%s, strength=%.2f, firstContext=%b, id=%s}",
                trigger.getClass().getSimpleName(),
                triggerStrength,
                isFirstContext(),
                getEventId().toString().substring(0, 8));
    }
}
