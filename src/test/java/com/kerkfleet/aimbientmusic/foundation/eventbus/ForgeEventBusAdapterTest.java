package com.kerkfleet.aimbientmusic.foundation.eventbus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.foundation.events.ConfigurationChangedEvent;
import com.kerkfleet.aimbientmusic.foundation.events.MusicEvent;

/**
 * Unit tests for ForgeEventBusAdapter.
 *
 * Tests all event bus functionality including:
 * - Event publishing and subscription
 * - Handler priority ordering
 * - Asynchronous event handling
 * - Error handling and recovery
 * - Resource cleanup
 *
 * @author KerkFleet
 */
class ForgeEventBusAdapterTest {

    private ForgeEventBusAdapter eventBus;

    @BeforeEach
    void setUp() {
        eventBus = new ForgeEventBusAdapter();
    }

    @AfterEach
    void tearDown() {
        if (eventBus != null) {
            eventBus.shutdown();
        }
    }

    @Test
    @DisplayName("Should publish events to registered handlers")
    void shouldPublishEventsToRegisteredHandlers() throws InterruptedException {
        // Arrange
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<ConfigurationChangedEvent> receivedEvent = new AtomicReference<>();

        EventHandler<ConfigurationChangedEvent> handler = new TestEventHandler<>(
                event -> {
                    receivedEvent.set(event);
                    latch.countDown();
                },
                ConfigurationChangedEvent.class);

        ConfigurationChangedEvent originalEvent = sampleEvent("0.8", "0.9");

        // Act
        eventBus.subscribe(ConfigurationChangedEvent.class, handler);
        eventBus.publish(originalEvent);

        // Assert
        assertTrue(latch.await(5, TimeUnit.SECONDS), "Handler should be called within timeout");
        assertNotNull(receivedEvent.get(), "Event should be received by handler");
        assertEquals(originalEvent.getEventId(), receivedEvent.get().getEventId(),
                "Received event should match published event");
        assertEquals("music.audio.volume", receivedEvent.get().getConfigurationPath(),
                "Configuration path should be preserved");
        assertEquals("0.9", receivedEvent.get().getNewValue(), "New value should be preserved");
    }

    @Test
    @DisplayName("Should handle null event gracefully")
    void shouldHandleNullEventGracefully() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> eventBus.publish(null),
                "Publishing null event should throw IllegalArgumentException");
        assertEquals("Event cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should handle null event type in subscription")
    void shouldHandleNullEventTypeInSubscription() {
        // Arrange
        EventHandler<ConfigurationChangedEvent> handler = new TestEventHandler<>(
                event -> {
                },
                ConfigurationChangedEvent.class);

        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> eventBus.subscribe(null, handler),
                "Subscribing with null event type should throw IllegalArgumentException");
        assertEquals("Event type cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should handle null handler in subscription")
    void shouldHandleNullHandlerInSubscription() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> eventBus.subscribe(ConfigurationChangedEvent.class, null),
                "Subscribing with null handler should throw IllegalArgumentException");
        assertEquals("Handler cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should execute handlers in priority order")
    void shouldExecuteHandlersInPriorityOrder() throws InterruptedException {
        // Arrange
        CountDownLatch latch = new CountDownLatch(3);
        AtomicInteger executionOrder = new AtomicInteger(0);
        AtomicInteger highPriorityOrder = new AtomicInteger(-1);
        AtomicInteger mediumPriorityOrder = new AtomicInteger(-1);
        AtomicInteger lowPriorityOrder = new AtomicInteger(-1);

        EventHandler<ConfigurationChangedEvent> highPriorityHandler = new TestEventHandler<>(
                event -> {
                    highPriorityOrder.set(executionOrder.getAndIncrement());
                    latch.countDown();
                },
                ConfigurationChangedEvent.class,
                100 // High priority
        );

        EventHandler<ConfigurationChangedEvent> mediumPriorityHandler = new TestEventHandler<>(
                event -> {
                    mediumPriorityOrder.set(executionOrder.getAndIncrement());
                    latch.countDown();
                },
                ConfigurationChangedEvent.class,
                50 // Medium priority
        );

        EventHandler<ConfigurationChangedEvent> lowPriorityHandler = new TestEventHandler<>(
                event -> {
                    lowPriorityOrder.set(executionOrder.getAndIncrement());
                    latch.countDown();
                },
                ConfigurationChangedEvent.class,
                10 // Low priority
        );

        // Act - Register in random order
        eventBus.subscribe(ConfigurationChangedEvent.class, mediumPriorityHandler);
        eventBus.subscribe(ConfigurationChangedEvent.class, lowPriorityHandler);
        eventBus.subscribe(ConfigurationChangedEvent.class, highPriorityHandler);
        eventBus.publish(sampleEvent("0.8", "0.9"));

        // Assert
        assertTrue(latch.await(5, TimeUnit.SECONDS), "All handlers should be called within timeout");
        assertEquals(0, highPriorityOrder.get(), "High priority handler should execute first");
        assertEquals(1, mediumPriorityOrder.get(), "Medium priority handler should execute second");
        assertEquals(2, lowPriorityOrder.get(), "Low priority handler should execute third");
    }

    @Test
    @DisplayName("Should unsubscribe handlers correctly")
    void shouldUnsubscribeHandlersCorrectly() throws InterruptedException {
        // Arrange
        AtomicInteger callCount = new AtomicInteger(0);
        EventHandler<ConfigurationChangedEvent> handler = new TestEventHandler<>(
                event -> callCount.incrementAndGet(),
                ConfigurationChangedEvent.class);

        // Act
        eventBus.subscribe(ConfigurationChangedEvent.class, handler);
        assertEquals(1, eventBus.getHandlerCount(ConfigurationChangedEvent.class), "Should have one handler");

        eventBus.publish(sampleEvent("0.8", "0.9"));
        Thread.sleep(100); // Give time for event processing

        eventBus.unsubscribe(handler);
        assertEquals(0, eventBus.getHandlerCount(ConfigurationChangedEvent.class),
                "Should have no handlers after unsubscribe");

        eventBus.publish(sampleEvent("0.9", "1.0"));
        Thread.sleep(100); // Give time for potential event processing

        // Assert
        assertEquals(1, callCount.get(), "Handler should only be called once (before unsubscribe)");
    }

    @Test
    @DisplayName("Should handle events asynchronously when configured")
    void shouldHandleEventsAsynchronouslyWhenConfigured() throws InterruptedException {
        // Arrange
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> handlerThreadName = new AtomicReference<>();
        String publisherThreadName = Thread.currentThread().getName();

        EventHandler<ConfigurationChangedEvent> asyncHandler = new TestEventHandler<>(
                event -> {
                    handlerThreadName.set(Thread.currentThread().getName());
                    latch.countDown();
                },
                ConfigurationChangedEvent.class,
                0,
                true // Async
        );

        // Act
        eventBus.subscribe(ConfigurationChangedEvent.class, asyncHandler);
        eventBus.publish(sampleEvent("0.8", "0.9"));

        // Assert
        assertTrue(latch.await(5, TimeUnit.SECONDS), "Async handler should be called within timeout");
        assertNotNull(handlerThreadName.get(), "Handler thread name should be set");
        assertNotEquals(publisherThreadName, handlerThreadName.get(),
                "Handler should run on different thread than publisher");
        assertTrue(handlerThreadName.get().contains("AImbientMusic-AsyncEventHandler"),
                "Handler should run on dedicated async thread");
    }

    @Test
    @DisplayName("Should handle handler exceptions gracefully")
    void shouldHandleHandlerExceptionsGracefully() throws InterruptedException {
        // Arrange
        CountDownLatch goodHandlerLatch = new CountDownLatch(1);
        AtomicInteger goodHandlerCallCount = new AtomicInteger(0);

        EventHandler<ConfigurationChangedEvent> faultyHandler = new TestEventHandler<>(
                event -> {
                    throw new RuntimeException("Test exception from handler");
                },
                ConfigurationChangedEvent.class,
                100 // High priority
        );

        EventHandler<ConfigurationChangedEvent> goodHandler = new TestEventHandler<>(
                event -> {
                    goodHandlerCallCount.incrementAndGet();
                    goodHandlerLatch.countDown();
                },
                ConfigurationChangedEvent.class,
                50 // Lower priority
        );

        // Act
        eventBus.subscribe(ConfigurationChangedEvent.class, faultyHandler);
        eventBus.subscribe(ConfigurationChangedEvent.class, goodHandler);
        eventBus.publish(sampleEvent("0.8", "0.9"));

        // Assert
        assertTrue(goodHandlerLatch.await(5, TimeUnit.SECONDS),
                "Good handler should still be called despite faulty handler");
        assertEquals(1, goodHandlerCallCount.get(),
                "Good handler should be called exactly once");
        assertEquals(2, eventBus.getHandlerCount(ConfigurationChangedEvent.class),
                "Both handlers should remain registered");
    }

    @Test
    @DisplayName("Should return correct handler counts")
    void shouldReturnCorrectHandlerCounts() {
        // Arrange
        EventHandler<ConfigurationChangedEvent> handler1 = new TestEventHandler<>(event -> {
        }, ConfigurationChangedEvent.class);
        EventHandler<ConfigurationChangedEvent> handler2 = new TestEventHandler<>(event -> {
        }, ConfigurationChangedEvent.class);
        EventHandler<TestMusicEvent> handler3 = new TestEventHandler<>(event -> {
        }, TestMusicEvent.class);

        // Act & Assert
        assertEquals(0, eventBus.getHandlerCount(ConfigurationChangedEvent.class),
                "Should start with no handlers");

        eventBus.subscribe(ConfigurationChangedEvent.class, handler1);
        assertEquals(1, eventBus.getHandlerCount(ConfigurationChangedEvent.class));

        eventBus.subscribe(ConfigurationChangedEvent.class, handler2);
        assertEquals(2, eventBus.getHandlerCount(ConfigurationChangedEvent.class));

        eventBus.subscribe(TestMusicEvent.class, handler3);
        assertEquals(2, eventBus.getHandlerCount(ConfigurationChangedEvent.class),
                "Different event type should not affect count");
        assertEquals(1, eventBus.getHandlerCount(TestMusicEvent.class));

        eventBus.unsubscribe(handler1);
        assertEquals(1, eventBus.getHandlerCount(ConfigurationChangedEvent.class));
    }

    @Test
    @DisplayName("Should track processing state correctly")
    void shouldTrackProcessingStateCorrectly() throws InterruptedException {
        // Arrange
        CountDownLatch handlerStartLatch = new CountDownLatch(1);
        CountDownLatch testCompleteLatch = new CountDownLatch(1);
        AtomicReference<Boolean> wasProcessingDuringEvent = new AtomicReference<>();

        EventHandler<ConfigurationChangedEvent> handler = new TestEventHandler<>(
                event -> {
                    wasProcessingDuringEvent.set(eventBus.isProcessing());
                    handlerStartLatch.countDown();
                    try {
                        if (!testCompleteLatch.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Timed out waiting for test completion");
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                },
                ConfigurationChangedEvent.class);

        // Act
        assertFalse(eventBus.isProcessing(), "Should not be processing initially");

        eventBus.subscribe(ConfigurationChangedEvent.class, handler);
        eventBus.publish(sampleEvent("0.8", "0.9"));

        assertTrue(handlerStartLatch.await(5, TimeUnit.SECONDS), "Handler should start within timeout");
        testCompleteLatch.countDown();

        // Give some time for processing to complete
        Thread.sleep(100);

        // Assert
        assertTrue(wasProcessingDuringEvent.get(), "Should be processing during event handling");
        assertFalse(eventBus.isProcessing(), "Should not be processing after event completion");
    }

    @Test
    @DisplayName("Should ignore operations after shutdown")
    void shouldIgnoreOperationsAfterShutdown() throws InterruptedException {
        // Arrange
        AtomicInteger callCount = new AtomicInteger(0);
        EventHandler<ConfigurationChangedEvent> handler = new TestEventHandler<>(
                event -> callCount.incrementAndGet(),
                ConfigurationChangedEvent.class);

        eventBus.subscribe(ConfigurationChangedEvent.class, handler);
        assertEquals(1, eventBus.getHandlerCount(ConfigurationChangedEvent.class));

        // Act
        eventBus.shutdown();

        // Try to publish after shutdown
        eventBus.publish(sampleEvent("0.8", "0.9"));
        Thread.sleep(100);

        // Try to subscribe after shutdown
        EventHandler<ConfigurationChangedEvent> newHandler = new TestEventHandler<>(
                event -> callCount.incrementAndGet(),
                ConfigurationChangedEvent.class);
        eventBus.subscribe(ConfigurationChangedEvent.class, newHandler);

        // Assert
        assertEquals(0, callCount.get(), "No handlers should be called after shutdown");
        assertEquals(0, eventBus.getHandlerCount(ConfigurationChangedEvent.class),
                "No handlers should be registered after shutdown");
    }

    @Test
    @DisplayName("Should handle multiple events of different types")
    void shouldHandleMultipleEventsOfDifferentTypes() throws InterruptedException {
        // Arrange
        CountDownLatch latch = new CountDownLatch(2);
        AtomicInteger contextEventCount = new AtomicInteger(0);
        AtomicInteger stateEventCount = new AtomicInteger(0);

        EventHandler<ConfigurationChangedEvent> contextHandler = new TestEventHandler<>(
                event -> {
                    contextEventCount.incrementAndGet();
                    latch.countDown();
                },
                ConfigurationChangedEvent.class);

        EventHandler<TestMusicEvent> stateHandler = new TestEventHandler<>(
                event -> {
                    stateEventCount.incrementAndGet();
                    latch.countDown();
                },
                TestMusicEvent.class);

        // Act
        eventBus.subscribe(ConfigurationChangedEvent.class, contextHandler);
        eventBus.subscribe(TestMusicEvent.class, stateHandler);

        eventBus.publish(sampleEvent("0.8", "0.9"));
        eventBus.publish(new TestMusicEvent());

        // Assert
        assertTrue(latch.await(5, TimeUnit.SECONDS), "Both handlers should be called within timeout");
        assertEquals(1, contextEventCount.get(), "Context handler should be called once");
        assertEquals(1, stateEventCount.get(), "State handler should be called once");
    }

    private static ConfigurationChangedEvent sampleEvent(String oldValue, String newValue) {
        return new ConfigurationChangedEvent("music.audio.volume", oldValue, newValue);
    }

    /**
     * Test-only event used to prove handler counts stay isolated by type.
     */
    private static final class TestMusicEvent extends MusicEvent {
    }

    /**
     * Test implementation of EventHandler for testing purposes.
     */
    private static class TestEventHandler<T extends MusicEvent> implements EventHandler<T> {
        private final java.util.function.Consumer<T> handler;
        private final Class<T> eventType;
        private final int priority;
        private final boolean async;

        public TestEventHandler(java.util.function.Consumer<T> handler, Class<T> eventType) {
            this(handler, eventType, 0, false);
        }

        public TestEventHandler(java.util.function.Consumer<T> handler, Class<T> eventType, int priority) {
            this(handler, eventType, priority, false);
        }

        public TestEventHandler(java.util.function.Consumer<T> handler, Class<T> eventType, int priority,
                boolean async) {
            this.handler = handler;
            this.eventType = eventType;
            this.priority = priority;
            this.async = async;
        }

        @Override
        public void handle(T event) {
            handler.accept(event);
        }

        @Override
        public Class<T> getEventType() {
            return eventType;
        }

        @Override
        public int getPriority() {
            return priority;
        }

        @Override
        public boolean isAsync() {
            return async;
        }
    }
}
