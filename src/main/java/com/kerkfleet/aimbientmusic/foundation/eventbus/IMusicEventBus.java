package com.kerkfleet.aimbientmusic.foundation.eventbus;

import com.kerkfleet.aimbientmusic.foundation.events.MusicEvent;

/**
 * Core event bus interface for the AImbient Music system.
 * 
 * ALL communication between layers MUST go through this event system.
 * This ensures loose coupling and testability across the entire architecture.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IMusicEventBus {

    /**
     * Publishes an event to all registered handlers.
     * 
     * @param event the event to publish (must not be null)
     * @throws IllegalArgumentException if event is null
     */
    void publish(MusicEvent event);

    /**
     * Subscribes a handler to receive events of a specific type.
     * 
     * @param <T>       the event type
     * @param eventType the class of events to handle
     * @param handler   the handler to register
     * @throws IllegalArgumentException if eventType or handler is null
     */
    <T extends MusicEvent> void subscribe(Class<T> eventType, EventHandler<T> handler);

    /**
     * Unsubscribes a handler from receiving any events.
     * 
     * @param handler the handler to unregister
     */
    void unsubscribe(EventHandler<?> handler);

    /**
     * Gets the number of handlers registered for a specific event type.
     * Useful for debugging and monitoring.
     * 
     * @param eventType the event type to check
     * @return the number of registered handlers
     */
    int getHandlerCount(Class<? extends MusicEvent> eventType);

    /**
     * Checks if the event bus is currently processing events.
     * 
     * @return true if events are being processed, false otherwise
     */
    boolean isProcessing();

    /**
     * Shuts down the event bus and cleans up resources.
     * Should be called when the mod is unloaded.
     */
    void shutdown();
}
