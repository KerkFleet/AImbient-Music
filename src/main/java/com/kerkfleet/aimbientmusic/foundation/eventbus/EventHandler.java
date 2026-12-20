package com.kerkfleet.aimbientmusic.foundation.eventbus;

import com.kerkfleet.aimbientmusic.foundation.events.MusicEvent;

/**
 * Interface for handling specific types of music events.
 * 
 * All event handlers in the AImbient Music system must implement this interface
 * to ensure type safety and proper event dispatching.
 * 
 * @param <T> the type of event this handler processes
 * @author KerkFleet
 * @since 1.0.0
 */
@FunctionalInterface
public interface EventHandler<T extends MusicEvent> {

    /**
     * Handles the provided event.
     * 
     * Implementations should:
     * - Process the event quickly to avoid blocking other handlers
     * - Not throw exceptions unless absolutely necessary
     * - Log any errors appropriately
     * - Be thread-safe if the event bus supports concurrent processing
     * 
     * @param event the event to handle (guaranteed to be non-null)
     */
    void handle(T event);

    /**
     * Gets the type of event this handler processes.
     * 
     * This method enables the event bus to perform type-safe dispatching
     * and is used for registration and validation.
     * 
     * @return the event type class
     */
    default Class<T> getEventType() {
        // This is a default implementation that works for most cases
        // Individual handlers can override if they need custom behavior
        throw new UnsupportedOperationException(
                "EventHandler implementations must override getEventType() or use lambda with explicit type");
    }

    /**
     * Gets the priority of this handler.
     * 
     * Handlers with higher priority values are executed first.
     * Default priority is 0.
     * 
     * @return the handler priority
     */
    default int getPriority() {
        return 0;
    }

    /**
     * Determines if this handler should receive events asynchronously.
     * 
     * Asynchronous handlers do not block the event publishing thread,
     * but may receive events out of order.
     * 
     * @return true if this handler should be called asynchronously
     */
    default boolean isAsync() {
        return false;
    }
}
