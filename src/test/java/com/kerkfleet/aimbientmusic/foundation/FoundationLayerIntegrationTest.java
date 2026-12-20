package com.kerkfleet.aimbientmusic.foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.foundation.eventbus.EventHandler;
import com.kerkfleet.aimbientmusic.foundation.eventbus.ForgeEventBusAdapter;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.ConfigurationChangedEvent;

/**
 * Integration test for Foundation Layer components.
 *
 * Verifies that the event system works correctly with real implementations.
 *
 * @author KerkFleet
 */
class FoundationLayerIntegrationTest {

    private IMusicEventBus eventBus;

    @BeforeEach
    void setUp() {
        eventBus = new ForgeEventBusAdapter();
    }

    @AfterEach
    void tearDown() {
        eventBus.shutdown();
    }

    @Test
    @DisplayName("Should publish and handle events correctly")
    void shouldPublishAndHandleEvents() throws InterruptedException {
        // Arrange
        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger handlerCallCount = new AtomicInteger(0);

        EventHandler<ConfigurationChangedEvent> handler = new EventHandler<ConfigurationChangedEvent>() {
            @Override
            public void handle(ConfigurationChangedEvent event) {
                handlerCallCount.incrementAndGet();
                assertEquals("music.audio.volume", event.getConfigurationPath());
                assertEquals("0.8", event.getOldValue());
                assertEquals("0.9", event.getNewValue());
                latch.countDown();
            }

            @Override
            public Class<ConfigurationChangedEvent> getEventType() {
                return ConfigurationChangedEvent.class;
            }
        };

        // Act
        eventBus.subscribe(ConfigurationChangedEvent.class, handler);
        eventBus.publish(new ConfigurationChangedEvent("music.audio.volume", "0.8", "0.9"));

        // Assert
        assertTrue(latch.await(5, TimeUnit.SECONDS), "Event handler should be called within timeout");
        assertEquals(1, handlerCallCount.get(), "Handler should be called exactly once");
        assertEquals(1, eventBus.getHandlerCount(ConfigurationChangedEvent.class),
                "Should have one handler registered");
    }

    @Test
    @DisplayName("Should handle multiple handlers with priority")
    void shouldHandleMultipleHandlersWithPriority() throws InterruptedException {
        // Arrange
        CountDownLatch latch = new CountDownLatch(2);
        AtomicInteger callOrder = new AtomicInteger(0);
        AtomicInteger highPriorityOrder = new AtomicInteger(-1);
        AtomicInteger lowPriorityOrder = new AtomicInteger(-1);

        EventHandler<ConfigurationChangedEvent> highPriorityHandler =
                new EventHandler<ConfigurationChangedEvent>() {
                    @Override
                    public void handle(ConfigurationChangedEvent event) {
                        highPriorityOrder.set(callOrder.getAndIncrement());
                        latch.countDown();
                    }

                    @Override
                    public Class<ConfigurationChangedEvent> getEventType() {
                        return ConfigurationChangedEvent.class;
                    }

                    @Override
                    public int getPriority() {
                        return 100;
                    }
                };

        EventHandler<ConfigurationChangedEvent> lowPriorityHandler =
                new EventHandler<ConfigurationChangedEvent>() {
                    @Override
                    public void handle(ConfigurationChangedEvent event) {
                        lowPriorityOrder.set(callOrder.getAndIncrement());
                        latch.countDown();
                    }

                    @Override
                    public Class<ConfigurationChangedEvent> getEventType() {
                        return ConfigurationChangedEvent.class;
                    }

                    @Override
                    public int getPriority() {
                        return 10;
                    }
                };

        // Act
        eventBus.subscribe(ConfigurationChangedEvent.class, lowPriorityHandler);
        eventBus.subscribe(ConfigurationChangedEvent.class, highPriorityHandler);
        eventBus.publish(new ConfigurationChangedEvent("music.audio.volume", "0.8", "0.9"));

        // Assert
        assertTrue(latch.await(5, TimeUnit.SECONDS), "Both handlers should be called within timeout");
        assertEquals(0, highPriorityOrder.get(), "High priority handler should be called first");
        assertEquals(1, lowPriorityOrder.get(), "Low priority handler should be called second");
    }

    @Test
    @DisplayName("Should unsubscribe handlers correctly")
    void shouldUnsubscribeHandlers() throws InterruptedException {
        // Arrange
        AtomicInteger callCount = new AtomicInteger(0);

        EventHandler<ConfigurationChangedEvent> handler = new EventHandler<ConfigurationChangedEvent>() {
            @Override
            public void handle(ConfigurationChangedEvent event) {
                callCount.incrementAndGet();
            }

            @Override
            public Class<ConfigurationChangedEvent> getEventType() {
                return ConfigurationChangedEvent.class;
            }
        };

        // Act
        eventBus.subscribe(ConfigurationChangedEvent.class, handler);
        eventBus.publish(new ConfigurationChangedEvent("music.audio.volume", "0.8", "0.9"));
        Thread.sleep(100); // Give time for event to be processed

        eventBus.unsubscribe(handler);
        eventBus.publish(new ConfigurationChangedEvent("music.audio.volume", "0.9", "1.0"));
        Thread.sleep(100); // Give time for event to be processed

        // Assert
        assertEquals(1, callCount.get(), "Handler should only be called once (before unsubscribe)");
        assertEquals(0, eventBus.getHandlerCount(ConfigurationChangedEvent.class),
                "Should have no handlers after unsubscribe");
    }
}
