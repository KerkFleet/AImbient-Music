package com.kerkfleet.aimbientmusic.foundation.eventbus;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.events.ConfigurationChangedEvent;
import com.kerkfleet.aimbientmusic.foundation.events.MusicEvent;

/**
 * Minecraft Forge-based implementation of the music event bus.
 * 
 * This implementation provides:
 * - Thread-safe event publishing and subscription
 * - Priority-based handler ordering
 * - Asynchronous event handling support
 * - Proper resource cleanup
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ForgeEventBusAdapter implements IMusicEventBus {

    private static final Logger LOGGER = LogManager.getLogger(ForgeEventBusAdapter.class);

    // Map of event types to their registered handlers
    private final Map<Class<? extends MusicEvent>, List<HandlerWrapper<?>>> handlerMap;

    // Executor service for asynchronous event handling
    private final ExecutorService asyncExecutor;

    // Flag to track if the event bus is currently processing
    private final AtomicBoolean isProcessing;

    // Flag to track if the event bus has been shutdown
    private final AtomicBoolean isShutdown;

    /**
     * Creates a new Forge event bus adapter.
     */
    public ForgeEventBusAdapter() {
        this.handlerMap = new ConcurrentHashMap<>();
        this.asyncExecutor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "AImbientMusic-AsyncEventHandler");
            t.setDaemon(true);
            return t;
        });
        this.isProcessing = new AtomicBoolean(false);
        this.isShutdown = new AtomicBoolean(false);

        LOGGER.info("ForgeEventBusAdapter initialized");
    }

    @Override
    public void publish(MusicEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("Event cannot be null");
        }

        if (isShutdown.get()) {
            LOGGER.warn("Attempted to publish event {} after shutdown", event.getClass().getSimpleName());
            return;
        }

        isProcessing.set(true);
        try {
            Class<? extends MusicEvent> eventType = event.getClass();
            List<HandlerWrapper<?>> handlers = handlerMap.get(eventType);

            if (handlers == null || handlers.isEmpty()) {
                // Configuration changes publish with no subscribers in production wiring.
                if (!ConfigurationChangedEvent.class.equals(eventType)) {
                    LOGGER.debug("No handlers registered for event type: {}", eventType.getSimpleName());
                }
                return;
            }

            LOGGER.debug("Publishing {} to {} handlers", eventType.getSimpleName(), handlers.size());

            // Process handlers in priority order
            for (HandlerWrapper<?> wrapper : handlers) {
                try {
                    if (wrapper.isAsync()) {
                        // Handle asynchronously
                        asyncExecutor.execute(() -> handleEventSafely(wrapper, event));
                    } else {
                        // Handle synchronously
                        handleEventSafely(wrapper, event);
                    }
                } catch (Exception e) {
                    LOGGER.error("Error dispatching event {} to handler {}: {}",
                            eventType.getSimpleName(), wrapper.getHandler().getClass().getSimpleName(), e.getMessage(),
                            e);
                }
            }

        } finally {
            isProcessing.set(false);
        }
    }

    @Override
    public <T extends MusicEvent> void subscribe(Class<T> eventType, EventHandler<T> handler) {
        if (eventType == null) {
            throw new IllegalArgumentException("Event type cannot be null");
        }
        if (handler == null) {
            throw new IllegalArgumentException("Handler cannot be null");
        }

        if (isShutdown.get()) {
            LOGGER.warn("Attempted to subscribe handler after shutdown");
            return;
        }

        HandlerWrapper<T> wrapper = new HandlerWrapper<>(handler, eventType);

        handlerMap.computeIfAbsent(eventType, k -> new CopyOnWriteArrayList<>())
                .add((HandlerWrapper<?>) wrapper);

        // Sort handlers by priority (highest first)
        handlerMap.get(eventType).sort((a, b) -> Integer.compare(b.getPriority(), a.getPriority()));

        LOGGER.debug("Subscribed handler {} to event type {}",
                handler.getClass().getSimpleName(), eventType.getSimpleName());
    }

    @Override
    public void unsubscribe(EventHandler<?> handler) {
        if (handler == null) {
            return;
        }

        int removedCount = 0;
        for (List<HandlerWrapper<?>> handlers : handlerMap.values()) {
            if (handlers.removeIf(wrapper -> wrapper.getHandler().equals(handler))) {
                removedCount++;
            }
        }

        if (removedCount > 0) {
            LOGGER.debug("Unsubscribed handler {} from {} event types",
                    handler.getClass().getSimpleName(), removedCount);
        }
    }

    @Override
    public int getHandlerCount(Class<? extends MusicEvent> eventType) {
        List<HandlerWrapper<?>> handlers = handlerMap.get(eventType);
        return handlers != null ? handlers.size() : 0;
    }

    @Override
    public boolean isProcessing() {
        return isProcessing.get();
    }

    @Override
    public void shutdown() {
        if (isShutdown.compareAndSet(false, true)) {
            LOGGER.info("Shutting down ForgeEventBusAdapter");

            // Clear all handlers
            handlerMap.clear();

            // Shutdown async executor
            asyncExecutor.shutdown();

            LOGGER.info("ForgeEventBusAdapter shutdown complete");
        }
    }

    /**
     * Safely handles an event with proper error handling.
     */
    @SuppressWarnings("unchecked")
    private void handleEventSafely(HandlerWrapper<?> wrapper, MusicEvent event) {
        try {
            ((EventHandler<MusicEvent>) wrapper.getHandler()).handle(event);
        } catch (Exception e) {
            LOGGER.error("Error in event handler {}: {}",
                    wrapper.getHandler().getClass().getSimpleName(), e.getMessage(), e);
        }
    }

    /**
     * Wrapper class for event handlers that includes metadata.
     */
    private static class HandlerWrapper<T extends MusicEvent> {
        private final EventHandler<T> handler;
        private final int priority;
        private final boolean async;

        public HandlerWrapper(EventHandler<T> handler, Class<T> eventType) {
            this.handler = handler;
            this.priority = handler.getPriority();
            this.async = handler.isAsync();
        }

        public EventHandler<T> getHandler() {
            return handler;
        }

        public int getPriority() {
            return priority;
        }

        public boolean isAsync() {
            return async;
        }
    }
}
