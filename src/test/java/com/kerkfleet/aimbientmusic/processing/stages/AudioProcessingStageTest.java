package com.kerkfleet.aimbientmusic.processing.stages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackAction;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.MusicEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.foundation.events.TrackPlaybackEvent;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.AudioEngine;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.FileManager;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.ServerConnector;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.state.IMusicStateManager;
import com.kerkfleet.aimbientmusic.state.MusicState;
import com.kerkfleet.aimbientmusic.strategy.cooldown.ICooldownStrategy;
import com.kerkfleet.aimbientmusic.strategy.selection.ITrackSelectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.selection.TrackSelectionResult;

/**
 * Tests saved-track playback and the generation fallback.
 *
 * @author KerkFleet
 */
class AudioProcessingStageTest {

    @Mock
    private ServerConnector serverConnector;

    @Mock
    private FileManager fileManager;

    @Mock
    private AudioEngine audioEngine;

    @Mock
    private ITrackSelectionStrategy selectionStrategy;

    @Mock
    private ICooldownStrategy cooldownStrategy;

    @Mock
    private IGameContext gameContext;

    @Mock
    private IAudioTrack savedTrack;

    @Mock
    private PipelineContext pipelineContext;

    @Mock
    private IMusicEventBus eventBus;

    @Mock
    private IMusicStateManager stateManager;

    @Mock
    private IConfigurationManager configManager;

    private AudioProcessingStage stage;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        stage = new AudioProcessingStage(
                serverConnector, fileManager, audioEngine, selectionStrategy, cooldownStrategy);
        when(pipelineContext.getEventBus()).thenReturn(eventBus);
        when(pipelineContext.getStateMachine()).thenReturn(stateManager);
        when(pipelineContext.getConfigManager()).thenReturn(configManager);
        when(stateManager.transitionTo(any(), anyString())).thenReturn(true);
        when(cooldownStrategy.isCooldownIncomplete()).thenReturn(false);
        when(audioEngine.fadeIn(any(), anyLong(), anyFloat()))
                .thenReturn(CompletableFuture.completedFuture(null));
        when(audioEngine.play(any(), anyFloat(), anyBoolean()))
                .thenReturn(CompletableFuture.completedFuture(null));
        when(audioEngine.isPlaying()).thenReturn(true);
        when(savedTrack.getId()).thenReturn("saved-1");
        when(savedTrack.shouldLoop()).thenReturn(false);
    }

    @Test
    @DisplayName("Should reject null dependencies")
    void shouldRejectNullDependencies() {
        assertThrows(NullPointerException.class,
                () -> new AudioProcessingStage(null, fileManager, audioEngine, selectionStrategy, cooldownStrategy));
        assertThrows(NullPointerException.class, () -> new AudioProcessingStage(
                serverConnector, null, audioEngine, selectionStrategy, cooldownStrategy));
        assertThrows(NullPointerException.class, () -> new AudioProcessingStage(
                serverConnector, fileManager, null, selectionStrategy, cooldownStrategy));
        assertThrows(NullPointerException.class, () -> new AudioProcessingStage(
                serverConnector, fileManager, audioEngine, null, cooldownStrategy));
        assertThrows(NullPointerException.class, () -> new AudioProcessingStage(
                serverConnector, fileManager, audioEngine, selectionStrategy, null));
    }

    @Test
    @DisplayName("Should play a saved track and record the cooldown")
    void shouldPlaySavedTrack() {
        when(pipelineContext.getSharedData(TrackSelectionStage.SHARED_DATA_RESULT, TrackSelectionResult.class))
                .thenReturn(TrackSelectionResult.reuse(savedTrack, 0.8, "reuse"));

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        assertEquals(AudioProcessingStage.PLAYED_SAVED, result.getMessage().orElseThrow());
        verify(serverConnector, never()).generateTrack(any(), anyInt());
        verify(serverConnector, never()).isServerAvailable();
        verify(serverConnector, never()).getServerStatus();
        verify(audioEngine).fadeIn(savedTrack, 2000L, 1.0f);
        verify(cooldownStrategy).recordSuccessfulPlay(anyLong(), eq(false));
        verify(cooldownStrategy, never()).recordGenerationFailure(anyLong());
        InOrder order = Mockito.inOrder(stateManager);
        order.verify(stateManager).transitionTo(eq(MusicState.ACTIVE_PROCESSING_LOADING_TRACK), anyString());
        order.verify(stateManager).transitionTo(eq(MusicState.ACTIVE_PROCESSING_PREPARING_PLAYBACK), anyString());
        order.verify(stateManager).transitionTo(eq(MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE), anyString());
        TrackPlaybackEvent playback = capturePlayback();
        assertTrue(playback.isSuccessful());
        assertEquals(PlaybackAction.FADE_IN, playback.getAction());
        assertEquals(savedTrack, playback.getTrack());
    }

    @Test
    @DisplayName("Should fall back to a similar saved track when generation fails")
    void shouldFallBackToSimilarTrack() throws IOException {
        when(gameContext.isNearBoss()).thenReturn(true);
        when(pipelineContext.getSharedData(TrackSelectionStage.SHARED_DATA_RESULT, TrackSelectionResult.class))
                .thenReturn(TrackSelectionResult.generate(0.0, "generate"));
        when(serverConnector.getMaxTrackDuration()).thenReturn(1);
        when(serverConnector.generateTrack(any(), anyInt()))
                .thenReturn(CompletableFuture.failedFuture(new IOException("fixture failed")));
        when(fileManager.loadAllTracks()).thenReturn(List.of(savedTrack));
        when(selectionStrategy.select(gameContext, List.of(savedTrack), false))
                .thenReturn(TrackSelectionResult.reuse(savedTrack, 0.7, "similar"));

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        assertEquals(AudioProcessingStage.PLAYED_FALLBACK, result.getMessage().orElseThrow());
        verify(serverConnector, never()).isServerAvailable();
        verify(selectionStrategy).select(gameContext, List.of(savedTrack), false);
        verify(audioEngine).fadeIn(savedTrack, 2000L, 1.0f);
        verify(cooldownStrategy).recordSuccessfulPlay(anyLong(), eq(true));
        verify(cooldownStrategy, never()).recordGenerationFailure(anyLong());
        verify(fileManager, never()).saveTrack(any(byte[].class), anyString(), anyString(), any());
        InOrder order = Mockito.inOrder(stateManager);
        order.verify(stateManager).transitionTo(eq(MusicState.ACTIVE_PROCESSING_GENERATING_TRACK), anyString());
        order.verify(stateManager).transitionTo(eq(MusicState.ACTIVE_PROCESSING_PREPARING_PLAYBACK), anyString());
        order.verify(stateManager).transitionTo(eq(MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE), anyString());
        assertTrue(capturePlayback().isSuccessful());
    }

    @Test
    @DisplayName("Should stop in silence when generation and the saved library both fail")
    void shouldStopInSilenceWhenNothingCanPlay() {
        when(cooldownStrategy.isCooldownIncomplete()).thenReturn(true);
        when(pipelineContext.getSharedData(TrackSelectionStage.SHARED_DATA_RESULT, TrackSelectionResult.class))
                .thenReturn(TrackSelectionResult.generate(0.0, "generate"));
        when(serverConnector.generateTrack(any(), anyInt()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("no fixture")));
        when(fileManager.loadAllTracks()).thenThrow(new IllegalStateException("disk"));
        when(selectionStrategy.select(eq(gameContext), eq(List.of()), eq(false)))
                .thenReturn(TrackSelectionResult.generate(0.0, "none"));

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        assertEquals(AudioProcessingStage.SILENCE_MESSAGE, result.getMessage().orElseThrow());
        verify(cooldownStrategy).recordGenerationFailure(anyLong());
        verify(cooldownStrategy, never()).recordSuccessfulPlay(anyLong(), anyBoolean());
        verify(audioEngine, never()).fadeIn(any(), anyLong(), anyFloat());
        verify(audioEngine, never()).play(any(), anyFloat(), anyBoolean());
        verify(stateManager).transitionTo(eq(MusicState.ACTIVE_PROCESSING_GENERATING_TRACK), anyString());
        verify(stateManager).transitionTo(
                eq(MusicState.IDLE_COOLDOWN_WAITING), eq(AudioProcessingStage.SILENCE_MESSAGE));
        verify(stateManager, never()).transitionTo(eq(MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE), anyString());
        assertFalse(captureEvents().stream().anyMatch(event -> event instanceof TrackPlaybackEvent));
        assertTrue(captureEvents().stream().anyMatch(event ->
                event instanceof PipelineStageCompletedEvent completed && !completed.isSuccessful()));
    }

    @Test
    @DisplayName("Should play a generated track")
    void shouldPlayGeneratedTrack() throws IOException {
        IAudioTrack generated = savedTrack;
        when(pipelineContext.getSharedData(TrackSelectionStage.SHARED_DATA_RESULT, TrackSelectionResult.class))
                .thenReturn(TrackSelectionResult.generate(0.0, "generate"));
        when(serverConnector.getMaxTrackDuration()).thenReturn(1);
        when(serverConnector.generateTrack(eq(gameContext), eq(1)))
                .thenReturn(CompletableFuture.completedFuture(new byte[] {1, 2, 3}));
        when(fileManager.saveTrack(any(byte[].class), anyString(), eq("wav"), eq(gameContext)))
                .thenReturn(CompletableFuture.completedFuture(generated));

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        assertEquals(AudioProcessingStage.PLAYED_GENERATED, result.getMessage().orElseThrow());
        verify(selectionStrategy, never()).select(any(), any(), anyBoolean());
        verify(serverConnector, never()).isServerAvailable();
        verify(cooldownStrategy).recordSuccessfulPlay(anyLong(), eq(false));
        verify(cooldownStrategy, never()).recordGenerationFailure(anyLong());
        assertEquals("AudioProcessingStage", stage.getStageName());
        assertEquals(80, stage.getPriority());
        assertFalse(stage.supportsAsyncExecution());
        assertTrue(stage.canProcess(gameContext));
        assertFalse(stage.canProcess(null));
        assertEquals("AudioProcessingStage", stage.getMetadata().getName());
    }

    @Test
    @DisplayName("Should not start a failure cooldown when generation is cancelled")
    void shouldNotRecordFailureWhenGenerationIsCancelled() {
        when(pipelineContext.getSharedData(TrackSelectionStage.SHARED_DATA_RESULT, TrackSelectionResult.class))
                .thenReturn(TrackSelectionResult.generate(0.0, "generate"));
        when(serverConnector.generateTrack(any(), anyInt()))
                .thenReturn(CompletableFuture.failedFuture(new CancellationException("left")));

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        assertEquals(AudioProcessingStage.GENERATION_CANCELLED, result.getMessage().orElseThrow());
        verify(cooldownStrategy, never()).recordSuccessfulPlay(anyLong(), anyBoolean());
        verify(cooldownStrategy, never()).recordGenerationFailure(anyLong());
        verify(selectionStrategy, never()).select(any(), any(), anyBoolean());
        verify(audioEngine, never()).fadeIn(any(), anyLong(), anyFloat());
        verify(audioEngine, never()).play(any(), anyFloat(), anyBoolean());
        verify(stateManager).transitionTo(
                eq(MusicState.IDLE_MONITORING), eq(AudioProcessingStage.GENERATION_CANCELLED));
    }

    @Test
    @DisplayName("Should stop when no selection result is present")
    void shouldStopWhenSelectionIsMissing() {
        when(pipelineContext.getSharedData(TrackSelectionStage.SHARED_DATA_RESULT, TrackSelectionResult.class))
                .thenReturn(null);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        verify(serverConnector, never()).generateTrack(any(), anyInt());
        verify(stateManager).transitionTo(eq(MusicState.IDLE_MONITORING), eq(AudioProcessingStage.NO_SELECTION));
    }

    @Test
    @DisplayName("Should publish an error when playback setup throws unexpectedly")
    void shouldPublishErrorWhenSetupThrows() {
        when(pipelineContext.getSharedData(TrackSelectionStage.SHARED_DATA_RESULT, TrackSelectionResult.class))
                .thenThrow(new IllegalStateException("shared data broken"));

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.isError());
        ArgumentCaptor<PipelineErrorEvent> captor = ArgumentCaptor.forClass(PipelineErrorEvent.class);
        verify(eventBus).publish(captor.capture());
        assertEquals("AudioProcessingStage", captor.getValue().getStageName());
    }

    private TrackPlaybackEvent capturePlayback() {
        for (MusicEvent event : captureEvents()) {
            if (event instanceof TrackPlaybackEvent playback) {
                return playback;
            }
        }
        throw new AssertionError("No TrackPlaybackEvent was published");
    }

    private java.util.List<MusicEvent> captureEvents() {
        ArgumentCaptor<MusicEvent> captor = ArgumentCaptor.forClass(MusicEvent.class);
        verify(eventBus, Mockito.atLeastOnce()).publish(captor.capture());
        return captor.getAllValues();
    }
}
