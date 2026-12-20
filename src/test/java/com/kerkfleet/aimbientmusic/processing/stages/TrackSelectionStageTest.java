package com.kerkfleet.aimbientmusic.processing.stages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.FileManager;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.strategy.selection.ITrackSelectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.selection.TrackSelectionResult;

/**
 * Tests for in-memory track choice.
 *
 * @author KerkFleet
 */
class TrackSelectionStageTest {

    @Mock
    private ITrackSelectionStrategy selectionStrategy;

    @Mock
    private FileManager fileManager;

    @Mock
    private IGameContext gameContext;

    @Mock
    private IAudioTrack savedTrack;

    @Mock
    private PipelineContext pipelineContext;

    @Mock
    private IMusicEventBus eventBus;

    private TrackSelectionStage stage;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        stage = new TrackSelectionStage(selectionStrategy, fileManager);
        when(pipelineContext.getEventBus()).thenReturn(eventBus);
    }

    @Test
    @DisplayName("Should reject null dependencies")
    void shouldRejectNullDependencies() {
        assertThrows(NullPointerException.class, () -> new TrackSelectionStage(null, fileManager));
        assertThrows(NullPointerException.class, () -> new TrackSelectionStage(selectionStrategy, null));
    }

    @Test
    @DisplayName("Should mark generate from the new-track flag without touching storage")
    void shouldPreferNewWithoutFileAccess() {
        when(pipelineContext.getSharedData(ProbabilityRollStage.SHARED_DATA_GENERATE_NEW, Boolean.class))
                .thenReturn(Boolean.TRUE);
        when(pipelineContext.getSharedData(TrackSelectionStage.SHARED_DATA_CANDIDATES, List.class))
                .thenReturn(List.of(savedTrack));
        TrackSelectionResult choice = TrackSelectionResult.generate(0.0, "New generation preferred");
        when(selectionStrategy.select(eq(gameContext), eq(List.of(savedTrack)), eq(true))).thenReturn(choice);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        verify(pipelineContext).setSharedData(TrackSelectionStage.SHARED_DATA_RESULT, choice);
        verifyNoInteractions(fileManager);
        assertEquals(fileManager, stage.getFileManager());
    }

    @Test
    @DisplayName("Should reuse a similar track supplied in memory")
    void shouldReuseSuppliedTrack() {
        when(pipelineContext.getSharedData(ProbabilityRollStage.SHARED_DATA_GENERATE_NEW, Boolean.class))
                .thenReturn(Boolean.FALSE);
        when(pipelineContext.getSharedData(TrackSelectionStage.SHARED_DATA_CANDIDATES, List.class))
                .thenReturn(List.of(savedTrack));
        TrackSelectionResult choice = TrackSelectionResult.reuse(savedTrack, 0.9, "Reusing similar saved track");
        when(selectionStrategy.select(gameContext, List.of(savedTrack), false)).thenReturn(choice);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        assertEquals(gameContext, result.getData().orElseThrow());
        verify(pipelineContext).setSharedData(TrackSelectionStage.SHARED_DATA_RESULT, choice);
        verifyNoInteractions(fileManager);
        ArgumentCaptor<PipelineStageCompletedEvent> captor = ArgumentCaptor.forClass(PipelineStageCompletedEvent.class);
        verify(eventBus).publish(captor.capture());
        assertTrue(captor.getValue().isSuccessful());
    }

    @Test
    @DisplayName("Should treat a missing candidate list as empty and still not read files")
    void shouldTreatMissingCandidatesAsEmpty() {
        when(pipelineContext.getSharedData(ProbabilityRollStage.SHARED_DATA_GENERATE_NEW, Boolean.class))
                .thenReturn(null);
        when(pipelineContext.getSharedData(TrackSelectionStage.SHARED_DATA_CANDIDATES, List.class))
                .thenReturn(null);
        TrackSelectionResult choice = TrackSelectionResult.generate(0.0, "No saved track met minimum similarity");
        when(selectionStrategy.select(gameContext, List.of(), false)).thenReturn(choice);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        verify(selectionStrategy).select(gameContext, List.of(), false);
        verify(fileManager, never()).loadAllTracks();
        verifyNoInteractions(fileManager);
    }

    @Test
    @DisplayName("Should publish an error when selection throws")
    void shouldPublishErrorWhenSelectionThrows() {
        when(selectionStrategy.select(any(), any(), anyBoolean()))
                .thenThrow(new IllegalStateException("selection failed"));

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.isError());
        ArgumentCaptor<PipelineErrorEvent> captor = ArgumentCaptor.forClass(PipelineErrorEvent.class);
        verify(eventBus).publish(captor.capture());
        assertEquals("TrackSelectionStage", captor.getValue().getStageName());
        verifyNoInteractions(fileManager);
    }

    @Test
    @DisplayName("Should stop for a null context")
    void shouldStopForNullContext() {
        assertFalse(stage.canProcess(null));
        assertTrue(stage.process(null, pipelineContext).shouldStop());
        verifyNoInteractions(fileManager);
        assertEquals("TrackSelectionStage", stage.getStageName());
    }
}
