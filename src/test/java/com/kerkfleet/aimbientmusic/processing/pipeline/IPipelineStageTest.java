package com.kerkfleet.aimbientmusic.processing.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Tests for IPipelineStage interface contract and default methods.
 * 
 * This test verifies that pipeline stages follow the expected contract
 * and that default method implementations work correctly.
 * 
 * @author KerkFleet
 */
class IPipelineStageTest {

    @Mock
    private IMusicEventBus eventBus;

    @Mock
    private IConfigurationManager configManager;

    @Mock
    private IGameContext gameContext;

    private PipelineContext context;
    private TestPipelineStage stage;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        context = new PipelineContext(eventBus, configManager, gameContext, "test-execution");
        stage = new TestPipelineStage();
    }

    @Test
    @DisplayName("Should have default priority of 100")
    void shouldHaveDefaultPriorityOf100() {
        assertEquals(100, stage.getPriority());
    }

    @Test
    @DisplayName("Should not support async execution by default")
    void shouldNotSupportAsyncExecutionByDefault() {
        assertFalse(stage.supportsAsyncExecution());
    }

    @Test
    @DisplayName("Should provide default metadata")
    void shouldProvideDefaultMetadata() {
        PipelineStageMetadata metadata = stage.getMetadata();

        assertNotNull(metadata);
        assertEquals("TestPipelineStage", metadata.getName());
        assertEquals("Pipeline stage: TestPipelineStage", metadata.getDescription());
    }

    @Test
    @DisplayName("Should process valid input successfully")
    void shouldProcessValidInputSuccessfully() {
        String input = "valid-input";

        PipelineResult<String> result = stage.process(input, context);

        assertTrue(result.shouldContinue());
        assertTrue(result.getData().isPresent());
        assertEquals("processed-valid-input", result.getData().get());
    }

    @Test
    @DisplayName("Should reject invalid input")
    void shouldRejectInvalidInput() {
        String input = "invalid-input";

        PipelineResult<String> result = stage.process(input, context);

        assertTrue(result.shouldStop());
        assertFalse(result.getData().isPresent());
        assertTrue(result.getMessage().isPresent());
        assertTrue(result.getMessage().get().contains("Cannot process"));
    }

    @Test
    @DisplayName("Should handle null input gracefully")
    void shouldHandleNullInputGracefully() {
        assertThrows(IllegalArgumentException.class, () -> {
            stage.process(null, context);
        });
    }

    @Test
    @DisplayName("Should handle null context gracefully")
    void shouldHandleNullContextGracefully() {
        assertThrows(IllegalArgumentException.class, () -> {
            stage.process("input", null);
        });
    }

    @Test
    @DisplayName("Should validate input using canProcess method")
    void shouldValidateInputUsingCanProcessMethod() {
        assertTrue(stage.canProcess("valid-input"));
        assertFalse(stage.canProcess("invalid-input"));
        assertFalse(stage.canProcess(null));
    }

    @Test
    @DisplayName("Should have consistent stage name")
    void shouldHaveConsistentStageName() {
        String stageName = stage.getStageName();

        assertNotNull(stageName);
        assertEquals("TestPipelineStage", stageName);

        // Stage name should be consistent across calls
        assertEquals(stageName, stage.getStageName());
    }

    @Test
    @DisplayName("Should handle processing errors gracefully")
    void shouldHandleProcessingErrorsGracefully() {
        TestPipelineStage errorStage = new TestPipelineStage() {
            @Override
            public PipelineResult<String> process(String input, PipelineContext context) {
                if ("error-input".equals(input)) {
                    throw new RuntimeException("Test error");
                }
                return super.process(input, context);
            }
        };

        // The stage itself might not handle errors, but this tests the contract
        // expectation
        assertThrows(RuntimeException.class, () -> {
            errorStage.process("error-input", context);
        });
    }

    /**
     * Test implementation of IPipelineStage for testing purposes.
     */
    private static class TestPipelineStage implements IPipelineStage<String, String> {

        @Override
        public PipelineResult<String> process(String input, PipelineContext context) {
            if (input == null) {
                throw new IllegalArgumentException("Input cannot be null");
            }
            if (context == null) {
                throw new IllegalArgumentException("Context cannot be null");
            }

            if (!canProcess(input)) {
                return PipelineResult.stop("Cannot process input: " + input);
            }

            return PipelineResult.continueWith("processed-" + input);
        }

        @Override
        public String getStageName() {
            return "TestPipelineStage";
        }

        @Override
        public boolean canProcess(String input) {
            return input != null && !input.equals("invalid-input");
        }
    }
}