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

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.eventbus.EventHandler;
import com.kerkfleet.aimbientmusic.foundation.eventbus.ForgeEventBusAdapter;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.ContextTickEvent;

/**
 * Integration test for Foundation Layer components.
 * 
 * Verifies that the event system works correctly with real implementations.
 * 
 * @author KerkFleet
 */
class FoundationLayerIntegrationTest {

    private IMusicEventBus eventBus;
    private TestGameContext testContext;

    @BeforeEach
    void setUp() {
        eventBus = new ForgeEventBusAdapter();
        testContext = new TestGameContext();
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

        EventHandler<ContextTickEvent> handler = new EventHandler<ContextTickEvent>() {
            @Override
            public void handle(ContextTickEvent event) {
                handlerCallCount.incrementAndGet();
                assertEquals(testContext, event.getGameContext());
                assertEquals(123L, event.getTickNumber());
                latch.countDown();
            }

            @Override
            public Class<ContextTickEvent> getEventType() {
                return ContextTickEvent.class;
            }
        };

        // Act
        eventBus.subscribe(ContextTickEvent.class, handler);
        eventBus.publish(new ContextTickEvent(testContext, 123L));

        // Assert
        assertTrue(latch.await(5, TimeUnit.SECONDS), "Event handler should be called within timeout");
        assertEquals(1, handlerCallCount.get(), "Handler should be called exactly once");
        assertEquals(1, eventBus.getHandlerCount(ContextTickEvent.class), "Should have one handler registered");
    }

    @Test
    @DisplayName("Should handle multiple handlers with priority")
    void shouldHandleMultipleHandlersWithPriority() throws InterruptedException {
        // Arrange
        CountDownLatch latch = new CountDownLatch(2);
        AtomicInteger callOrder = new AtomicInteger(0);
        AtomicInteger highPriorityOrder = new AtomicInteger(-1);
        AtomicInteger lowPriorityOrder = new AtomicInteger(-1);

        EventHandler<ContextTickEvent> highPriorityHandler = new EventHandler<ContextTickEvent>() {
            @Override
            public void handle(ContextTickEvent event) {
                highPriorityOrder.set(callOrder.getAndIncrement());
                latch.countDown();
            }

            @Override
            public Class<ContextTickEvent> getEventType() {
                return ContextTickEvent.class;
            }

            @Override
            public int getPriority() {
                return 100;
            }
        };

        EventHandler<ContextTickEvent> lowPriorityHandler = new EventHandler<ContextTickEvent>() {
            @Override
            public void handle(ContextTickEvent event) {
                lowPriorityOrder.set(callOrder.getAndIncrement());
                latch.countDown();
            }

            @Override
            public Class<ContextTickEvent> getEventType() {
                return ContextTickEvent.class;
            }

            @Override
            public int getPriority() {
                return 10;
            }
        };

        // Act
        eventBus.subscribe(ContextTickEvent.class, lowPriorityHandler); // Register low priority first
        eventBus.subscribe(ContextTickEvent.class, highPriorityHandler); // Register high priority second
        eventBus.publish(new ContextTickEvent(testContext, 456L));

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

        EventHandler<ContextTickEvent> handler = new EventHandler<ContextTickEvent>() {
            @Override
            public void handle(ContextTickEvent event) {
                callCount.incrementAndGet();
            }

            @Override
            public Class<ContextTickEvent> getEventType() {
                return ContextTickEvent.class;
            }
        };

        // Act
        eventBus.subscribe(ContextTickEvent.class, handler);
        eventBus.publish(new ContextTickEvent(testContext, 1L));
        Thread.sleep(100); // Give time for event to be processed

        eventBus.unsubscribe(handler);
        eventBus.publish(new ContextTickEvent(testContext, 2L));
        Thread.sleep(100); // Give time for event to be processed

        // Assert
        assertEquals(1, callCount.get(), "Handler should only be called once (before unsubscribe)");
        assertEquals(0, eventBus.getHandlerCount(ContextTickEvent.class), "Should have no handlers after unsubscribe");
    }

    /**
     * Test implementation of IGameContext.
     */
    private static class TestGameContext implements IGameContext {
        @Override
        public BiomeCategory getBiomeCategory() {
            return BiomeCategory.FOREST;
        }

        @Override
        public String getWeather() {
            return "clear";
        }

        @Override
        public String getTimeOfDay() {
            return "day";
        }

        @Override
        public String getDimension() {
            return "overworld";
        }

        @Override
        public boolean isUnderground() {
            return false;
        }

        @Override
        public String getCurrentActivity() {
            return "exploring";
        }

        @Override
        public String getHeightBand() {
            return "surface";
        }

        @Override
        public String getNearbyStructure() {
            return null;
        }

        @Override
        public boolean isInCombat() {
            return false;
        }

        @Override
        public boolean isNearBoss() {
            return false;
        }

        @Override
        public String getHealthLevel() {
            return "high";
        }

        @Override
        public int getNearbyMobCount() {
            return 0;
        }

        @Override
        public int getLightLevel() {
            return 15;
        }

        @Override
        public String getEquipment() {
            return "exploration";
        }

        @Override
        public boolean isMounted() {
            return false;
        }

        @Override
        public int getContextHash() {
            return 12345;
        }

        @Override
        public long getTimestamp() {
            return System.currentTimeMillis();
        }
    }
}
