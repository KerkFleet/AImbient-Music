package com.kerkfleet.aimbientmusic.processing.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Tests for PipelineContext class.
 * 
 * This test ensures that PipelineContext properly manages shared state
 * and provides access to required services for pipeline stages.
 * 
 * @author KerkFleet
 */
class PipelineContextTest {

    @Mock
    private IMusicEventBus eventBus;

    @Mock
    private IConfigurationManager configManager;

    @Mock
    private IGameContext gameContext;

    private PipelineContext context;
    private String executionId;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        executionId = "test-execution-123";
        context = new PipelineContext(eventBus, configManager, gameContext, executionId);
    }

    @Test
    @DisplayName("Should create context with required services")
    void shouldCreateContextWithRequiredServices() {
        assertNotNull(context);
        assertEquals(eventBus, context.getEventBus());
        assertEquals(configManager, context.getConfigManager());
        assertEquals(gameContext, context.getGameContext());
        assertEquals(executionId, context.getExecutionId());
    }

    @Test
    @DisplayName("Should throw exception for null event bus")
    void shouldThrowExceptionForNullEventBus() {
        assertThrows(NullPointerException.class, () -> {
            new PipelineContext(null, configManager, gameContext, executionId);
        });
    }

    @Test
    @DisplayName("Should throw exception for null config manager")
    void shouldThrowExceptionForNullConfigManager() {
        assertThrows(NullPointerException.class, () -> {
            new PipelineContext(eventBus, null, gameContext, executionId);
        });
    }

    @Test
    @DisplayName("Should throw exception for null game context")
    void shouldThrowExceptionForNullGameContext() {
        assertThrows(NullPointerException.class, () -> {
            new PipelineContext(eventBus, configManager, null, executionId);
        });
    }

    @Test
    @DisplayName("Should throw exception for null execution ID")
    void shouldThrowExceptionForNullExecutionId() {
        assertThrows(NullPointerException.class, () -> {
            new PipelineContext(eventBus, configManager, gameContext, null);
        });
    }

    @Test
    @DisplayName("Should track start time and calculate elapsed time")
    void shouldTrackStartTimeAndCalculateElapsedTime() throws InterruptedException {
        long startTime = context.getStartTime();
        assertTrue(startTime > 0);
        assertTrue(startTime <= System.currentTimeMillis());

        // Wait a small amount to ensure elapsed time increases
        Thread.sleep(10);

        long elapsedTime = context.getElapsedTime();
        assertTrue(elapsedTime >= 0);
        assertTrue(elapsedTime >= 10); // Should be at least the time we waited
    }

    @Test
    @DisplayName("Should store and retrieve shared data")
    void shouldStoreAndRetrieveSharedData() {
        String key = "test.key";
        String value = "test-value";

        // Store data
        context.setSharedData(key, value);

        // Retrieve data
        String retrieved = context.getSharedData(key, String.class);
        assertEquals(value, retrieved);

        // Check existence
        assertTrue(context.hasSharedData(key));
        assertTrue(context.getSharedDataKeys().contains(key));
    }

    @Test
    @DisplayName("Should handle different data types in shared data")
    void shouldHandleDifferentDataTypesInSharedData() {
        context.setSharedData("string.key", "string-value");
        context.setSharedData("integer.key", 42);
        context.setSharedData("boolean.key", true);

        assertEquals("string-value", context.getSharedData("string.key", String.class));
        assertEquals(Integer.valueOf(42), context.getSharedData("integer.key", Integer.class));
        assertEquals(Boolean.TRUE, context.getSharedData("boolean.key", Boolean.class));

        // Wrong type should return null
        assertNull(context.getSharedData("string.key", Integer.class));
    }

    @Test
    @DisplayName("Should handle null values in shared data")
    void shouldHandleNullValuesInSharedData() {
        String key = "null.key";

        // Setting null should remove the key
        context.setSharedData(key, "initial-value");
        assertTrue(context.hasSharedData(key));

        context.setSharedData(key, null);
        assertFalse(context.hasSharedData(key));
        assertNull(context.getSharedData(key, String.class));
    }

    @Test
    @DisplayName("Should remove shared data")
    void shouldRemoveSharedData() {
        String key = "removable.key";
        String value = "removable-value";

        context.setSharedData(key, value);
        assertTrue(context.hasSharedData(key));

        Object removed = context.removeSharedData(key);
        assertEquals(value, removed);
        assertFalse(context.hasSharedData(key));

        // Removing non-existent key should return null
        assertNull(context.removeSharedData("non-existent"));
    }

    @Test
    @DisplayName("Should provide shared data keys")
    void shouldProvideSharedDataKeys() {
        context.setSharedData("key1", "value1");
        context.setSharedData("key2", "value2");
        context.setSharedData("key3", "value3");

        Set<String> keys = context.getSharedDataKeys();
        assertEquals(3, keys.size());
        assertTrue(keys.contains("key1"));
        assertTrue(keys.contains("key2"));
        assertTrue(keys.contains("key3"));

        // Should be a copy, not the original
        keys.clear();
        assertEquals(3, context.getSharedDataKeys().size());
    }

    @Test
    @DisplayName("Should handle state machine reference")
    void shouldHandleStateMachineReference() {
        com.kerkfleet.aimbientmusic.state.IMusicStateManager stateMachine = mock(
                com.kerkfleet.aimbientmusic.state.IMusicStateManager.class);

        // Initially null
        assertNull(context.getStateMachine());

        // Set state machine
        context.setStateMachine(stateMachine);
        assertEquals(stateMachine, context.getStateMachine());

        // Mock the state machine to return true for canProcessTrigger
        when(stateMachine.canProcessTrigger()).thenReturn(true);

        // Can process trigger should work
        assertTrue(context.canProcessTrigger());
    }

    @Test
    @DisplayName("Should throw exception for null shared data key")
    void shouldThrowExceptionForNullSharedDataKey() {
        assertThrows(NullPointerException.class, () -> {
            context.setSharedData(null, "value");
        });

        assertThrows(NullPointerException.class, () -> {
            context.getSharedData(null, String.class);
        });
    }

    @Test
    @DisplayName("Should throw exception for null data type in getSharedData")
    void shouldThrowExceptionForNullDataTypeInGetSharedData() {
        assertThrows(NullPointerException.class, () -> {
            context.getSharedData("key", null);
        });
    }

    @Test
    @DisplayName("Should have proper toString implementation")
    void shouldHaveProperToStringImplementation() {
        context.setSharedData("test.key", "test-value");

        String toString = context.toString();

        assertNotNull(toString);
        assertTrue(toString.contains("PipelineContext"));
        assertTrue(toString.contains(executionId));
        assertTrue(toString.contains("elapsedTime"));
        assertTrue(toString.contains("sharedDataKeys"));
    }

    @Test
    @DisplayName("Should be thread-safe for shared data operations")
    void shouldBeThreadSafeForSharedDataOperations() throws InterruptedException {
        int numThreads = 10;
        int operationsPerThread = 100;
        Thread[] threads = new Thread[numThreads];

        // Create threads that concurrently modify shared data
        for (int i = 0; i < numThreads; i++) {
            final int threadId = i;
            threads[i] = new Thread(() -> {
                for (int j = 0; j < operationsPerThread; j++) {
                    String key = "thread-" + threadId + "-key-" + j;
                    String value = "thread-" + threadId + "-value-" + j;

                    context.setSharedData(key, value);
                    String retrieved = context.getSharedData(key, String.class);
                    assertEquals(value, retrieved);
                }
            });
        }

        // Start all threads
        for (Thread thread : threads) {
            thread.start();
        }

        // Wait for all threads to complete
        for (Thread thread : threads) {
            thread.join();
        }

        // Verify final state
        assertEquals(numThreads * operationsPerThread, context.getSharedDataKeys().size());
    }
}