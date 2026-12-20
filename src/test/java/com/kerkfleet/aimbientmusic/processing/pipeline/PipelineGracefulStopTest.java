package com.kerkfleet.aimbientmusic.processing.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.eventbus.ForgeEventBusAdapter;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineExecutionCompletedEvent;
import com.kerkfleet.aimbientmusic.processing.context.GameContext;

/**
 * Tests that a stage stop is published as a graceful stop, not a success.
 */
class PipelineGracefulStopTest {

    private final ForgeEventBusAdapter eventBus = new ForgeEventBusAdapter();
    private final List<PipelineExecutionCompletedEvent> events = new ArrayList<>();
    private MusicAlgorithmPipeline pipeline;

    @AfterEach
    void tearDown() {
        if (pipeline != null) {
            pipeline.shutdown();
        }
        eventBus.shutdown();
    }

    @Test
    @DisplayName("A stopped stage publishes a graceful stop event")
    void stoppedStagePublishesGracefulStop() {
        eventBus.subscribe(PipelineExecutionCompletedEvent.class, events::add);
        pipeline = newPipeline();
        pipeline.registerStage(new OutcomeStage(PipelineResult.stop("debounced")));

        PipelineExecutionResult result = pipeline.executeSync(sampleContext());

        assertTrue(result.isStopped());
        assertFalse(result.isSuccess());
        assertFalse(result.isError());
        assertEquals(1, events.size());
        assertTrue(events.get(0).isGracefulStop());
        assertFalse(events.get(0).isSuccess());
    }

    @Test
    @DisplayName("A finished pipeline publishes success, not a graceful stop")
    void finishedPipelinePublishesSuccess() {
        eventBus.subscribe(PipelineExecutionCompletedEvent.class, events::add);
        pipeline = newPipeline();
        pipeline.registerStage(new OutcomeStage(PipelineResult.continueWith("done", "ok")));

        PipelineExecutionResult result = pipeline.executeSync(sampleContext());

        assertTrue(result.isSuccess());
        assertEquals(1, events.size());
        assertTrue(events.get(0).isSuccess());
        assertFalse(events.get(0).isGracefulStop());
    }

    @Test
    @DisplayName("A failed stage publishes an error, not a graceful stop")
    void failedStagePublishesError() {
        eventBus.subscribe(PipelineExecutionCompletedEvent.class, events::add);
        pipeline = newPipeline();
        pipeline.registerStage(new OutcomeStage(PipelineResult.error("broken")));

        PipelineExecutionResult result = pipeline.executeSync(sampleContext());

        assertTrue(result.isError());
        assertEquals(1, events.size());
        assertFalse(events.get(0).isSuccess());
        assertFalse(events.get(0).isGracefulStop());
    }

    private MusicAlgorithmPipeline newPipeline() {
        IConfigurationManager configManager = Mockito.mock(IConfigurationManager.class);
        return new MusicAlgorithmPipeline(eventBus, configManager);
    }

    private static IGameContext sampleContext() {
        return GameContext.builder().build();
    }

    /**
     * Stage that returns a fixed result. Used only to drive pipeline completion.
     */
    private static final class OutcomeStage implements IPipelineStage<IGameContext, Object> {
        private final PipelineResult<Object> result;

        private OutcomeStage(PipelineResult<Object> result) {
            this.result = result;
        }

        @Override
        public PipelineResult<Object> process(IGameContext input, PipelineContext context) {
            return result;
        }

        @Override
        public String getStageName() {
            return "OutcomeStage";
        }

        @Override
        public boolean canProcess(IGameContext input) {
            return input != null;
        }
    }
}
