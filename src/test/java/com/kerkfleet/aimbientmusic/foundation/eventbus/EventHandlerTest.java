package com.kerkfleet.aimbientmusic.foundation.eventbus;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.foundation.events.ConfigurationChangedEvent;
import com.kerkfleet.aimbientmusic.foundation.events.MusicEvent;

/**
 * Unit tests for EventHandler interface and its default methods.
 *
 * Tests the contract behavior of event handlers including:
 * - Default method implementations
 * - Priority handling
 * - Async behavior flags
 * - Event type handling
 *
 * @author KerkFleet
 */
class EventHandlerTest {

    @Test
    @DisplayName("Should handle basic event processing")
    void shouldHandleBasicEventProcessing() {
        // Arrange
        AtomicInteger callCount = new AtomicInteger(0);
        EventHandler<ConfigurationChangedEvent> handler = new TestEventHandler<>(
                event -> callCount.incrementAndGet(),
                ConfigurationChangedEvent.class);

        ConfigurationChangedEvent event = sampleEvent("0.8", "0.9");

        // Act
        handler.handle(event);

        // Assert
        assertEquals(1, callCount.get());
        assertEquals(ConfigurationChangedEvent.class, handler.getEventType());
    }

    @Test
    @DisplayName("Should use default priority of 0")
    void shouldUseDefaultPriorityOfZero() {
        // Arrange
        EventHandler<ConfigurationChangedEvent> handler = new TestEventHandler<>(
                event -> {
                },
                ConfigurationChangedEvent.class);

        // Act & Assert
        assertEquals(0, handler.getPriority());
    }

    @Test
    @DisplayName("Should use default async behavior of false")
    void shouldUseDefaultAsyncBehaviorOfFalse() {
        // Arrange
        EventHandler<ConfigurationChangedEvent> handler = new TestEventHandler<>(
                event -> {
                },
                ConfigurationChangedEvent.class);

        // Act & Assert
        assertFalse(handler.isAsync());
    }

    @Test
    @DisplayName("Should support custom priority")
    void shouldSupportCustomPriority() {
        // Arrange
        EventHandler<ConfigurationChangedEvent> handler = new TestEventHandler<>(
                event -> {
                },
                ConfigurationChangedEvent.class,
                100);

        // Act & Assert
        assertEquals(100, handler.getPriority());
    }

    @Test
    @DisplayName("Should support async behavior")
    void shouldSupportAsyncBehavior() {
        // Arrange
        EventHandler<ConfigurationChangedEvent> handler = new TestEventHandler<>(
                event -> {
                },
                ConfigurationChangedEvent.class,
                0,
                true);

        // Act & Assert
        assertTrue(handler.isAsync());
    }

    @Test
    @DisplayName("Should throw UnsupportedOperationException for default getEventType")
    void shouldThrowUnsupportedOperationExceptionForDefaultGetEventType() {
        // Arrange
        EventHandler<ConfigurationChangedEvent> handlerWithoutEventType = event -> {
        };

        // Act & Assert
        UnsupportedOperationException exception = assertThrows(
                UnsupportedOperationException.class,
                handlerWithoutEventType::getEventType,
                "Default getEventType should throw UnsupportedOperationException");

        assertTrue(exception.getMessage().contains("EventHandler implementations must override getEventType()"));
    }

    @Test
    @DisplayName("Should handle lambda expressions properly")
    void shouldHandleLambdaExpressionsProperly() {
        // Arrange
        AtomicInteger callCount = new AtomicInteger(0);

        // Create handler as lambda (will need explicit event type)
        EventHandler<ConfigurationChangedEvent> lambdaHandler = new EventHandler<ConfigurationChangedEvent>() {
            @Override
            public void handle(ConfigurationChangedEvent event) {
                callCount.incrementAndGet();
            }

            @Override
            public Class<ConfigurationChangedEvent> getEventType() {
                return ConfigurationChangedEvent.class;
            }

            @Override
            public int getPriority() {
                return 50;
            }

            @Override
            public boolean isAsync() {
                return true;
            }
        };

        ConfigurationChangedEvent event = sampleEvent("0.8", "0.9");

        // Act
        lambdaHandler.handle(event);

        // Assert
        assertEquals(1, callCount.get());
        assertEquals(ConfigurationChangedEvent.class, lambdaHandler.getEventType());
        assertEquals(50, lambdaHandler.getPriority());
        assertTrue(lambdaHandler.isAsync());
    }

    @Test
    @DisplayName("Should handle different event types correctly")
    void shouldHandleDifferentEventTypesCorrectly() {
        // Test with different event types to ensure type safety
        AtomicInteger contextEventCount = new AtomicInteger(0);

        EventHandler<ConfigurationChangedEvent> contextHandler = new TestEventHandler<>(
                event -> {
                    assertNotNull(event.getConfigurationPath());
                    assertNotNull(event.getNewValue());
                    contextEventCount.incrementAndGet();
                },
                ConfigurationChangedEvent.class);

        ConfigurationChangedEvent contextEvent = sampleEvent("0.8", "0.9");

        // Act
        contextHandler.handle(contextEvent);

        // Assert
        assertEquals(1, contextEventCount.get());
        assertEquals(ConfigurationChangedEvent.class, contextHandler.getEventType());
    }

    @Test
    @DisplayName("Should support handler composition patterns")
    void shouldSupportHandlerCompositionPatterns() {
        // Test creating handlers that compose other handlers
        AtomicInteger primaryCount = new AtomicInteger(0);
        AtomicInteger secondaryCount = new AtomicInteger(0);

        EventHandler<ConfigurationChangedEvent> primaryHandler = new TestEventHandler<>(
                event -> primaryCount.incrementAndGet(),
                ConfigurationChangedEvent.class,
                100);

        EventHandler<ConfigurationChangedEvent> compositeHandler = new TestEventHandler<>(
                event -> {
                    primaryHandler.handle(event);
                    secondaryCount.incrementAndGet();
                },
                ConfigurationChangedEvent.class,
                50);

        ConfigurationChangedEvent event = sampleEvent("0.8", "0.9");

        // Act
        compositeHandler.handle(event);

        // Assert
        assertEquals(1, primaryCount.get());
        assertEquals(1, secondaryCount.get());
        assertEquals(100, primaryHandler.getPriority());
        assertEquals(50, compositeHandler.getPriority());
    }

    @Test
    @DisplayName("Should handle null events gracefully in implementations")
    void shouldHandleNullEventsGracefullyInImplementations() {
        // Note: The interface doesn't prevent null events, so implementations should
        // handle them
        EventHandler<ConfigurationChangedEvent> nullSafeHandler = new TestEventHandler<>(
                event -> {
                    if (event != null) {
                        assertNotNull(event.getConfigurationPath());
                    }
                },
                ConfigurationChangedEvent.class);

        // Act & Assert - Should not throw exception
        assertDoesNotThrow(() -> nullSafeHandler.handle(null));
    }

    @Test
    @DisplayName("Should support priority comparison patterns")
    void shouldSupportPriorityComparisonPatterns() {
        // Create handlers with different priorities
        EventHandler<ConfigurationChangedEvent> lowPriority = new TestEventHandler<>(event -> {
        }, ConfigurationChangedEvent.class, 10);
        EventHandler<ConfigurationChangedEvent> mediumPriority = new TestEventHandler<>(event -> {
        }, ConfigurationChangedEvent.class, 50);
        EventHandler<ConfigurationChangedEvent> highPriority = new TestEventHandler<>(event -> {
        }, ConfigurationChangedEvent.class, 100);

        // Test priority comparison (as would be used in event bus sorting)
        assertTrue(highPriority.getPriority() > mediumPriority.getPriority());
        assertTrue(mediumPriority.getPriority() > lowPriority.getPriority());

        // Test that we can sort by priority
        java.util.List<EventHandler<ConfigurationChangedEvent>> handlers = java.util.Arrays.asList(
                lowPriority, highPriority, mediumPriority);

        handlers.sort((a, b) -> Integer.compare(b.getPriority(), a.getPriority()));

        assertEquals(100, handlers.get(0).getPriority());
        assertEquals(50, handlers.get(1).getPriority());
        assertEquals(10, handlers.get(2).getPriority());
    }

    private static ConfigurationChangedEvent sampleEvent(String oldValue, String newValue) {
        return new ConfigurationChangedEvent("music.audio.volume", oldValue, newValue);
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
