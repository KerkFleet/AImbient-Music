package com.kerkfleet.aimbientmusic.state;

import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.eventbus.EventHandler;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.TriggerDetectedEvent;

/**
 * Event handler for trigger detection events.
 * 
 * This handler manages state transitions when a trigger is detected,
 * ensuring that the state machine transitions from IDLE_MONITORING to
 * ACTIVE_EVALUATING_CHECKING_COOLDOWN to begin the pipeline evaluation.
 * 
 * Per Algorithm.md:74, this handler prevents overlapping trigger processing
 * by only transitioning if the state machine allows it.
 * 
 * Responsibilities:
 * - Transition from IDLE_MONITORING -> ACTIVE_EVALUATING_CHECKING_COOLDOWN
 * - Prevent overlapping trigger processing
 * - Handle preemptive triggers (combat)
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class TriggerDetectedStateHandler implements EventHandler<TriggerDetectedEvent> {

    private static final Logger LOGGER = LogManager.getLogger(TriggerDetectedStateHandler.class);

    // Dependencies
    private final IMusicStateManager stateManager;

    /**
     * Creates a new TriggerDetectedStateHandler.
     * 
     * @param stateManager music state manager for state transitions
     * @param eventBus     event bus for publishing events (reserved for future use)
     */
    public TriggerDetectedStateHandler(IMusicStateManager stateManager, IMusicEventBus eventBus) {
        this.stateManager = Objects.requireNonNull(stateManager, "stateManager cannot be null");
        Objects.requireNonNull(eventBus, "eventBus cannot be null");
        // eventBus reserved for future event publishing needs
    }

    @Override
    public void handle(TriggerDetectedEvent event) {
        LOGGER.debug("Handling TriggerDetectedEvent: {}", event);

        try {
            // Check if state machine allows trigger processing
            if (!stateManager.canProcessTrigger()) {
                LOGGER.debug("State machine cannot process trigger in current state: {} - Ignoring trigger",
                        stateManager.getCurrentState());
                return;
            }

            // Transition to evaluation state
            boolean transitioned = stateManager.transitionTo(
                    MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN,
                    String.format("Trigger detected: %s", event.getTrigger().getDescription()));

            if (transitioned) {
                LOGGER.info("Transitioned to ACTIVE_EVALUATING_CHECKING_COOLDOWN for trigger: {} (strength: {})",
                        event.getTrigger().getType(),
                        event.getTriggerStrength());
            } else {
                LOGGER.warn("Failed to transition to evaluation state for trigger: {}",
                        event.getTrigger().getType());
            }

        } catch (Exception e) {
            LOGGER.error("Error handling trigger detection: {}", e.getMessage(), e);
        }
    }

    @Override
    public Class<TriggerDetectedEvent> getEventType() {
        return TriggerDetectedEvent.class;
    }
}
