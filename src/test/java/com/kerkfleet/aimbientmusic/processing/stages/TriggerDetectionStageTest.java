package com.kerkfleet.aimbientmusic.processing.stages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.ITrigger;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.MusicEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.TriggerDetectedEvent;
import com.kerkfleet.aimbientmusic.processing.context.IContextComparator;
import com.kerkfleet.aimbientmusic.processing.context.PropertyChange;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.strategy.triggers.CompositeTriggerDetector;
import com.kerkfleet.aimbientmusic.strategy.triggers.ObservedChange;

/**
 * Tests for trigger selection, shared data, and event publication.
 */
class TriggerDetectionStageTest {

    private IConfigurationManager configManager;
    private IMusicEventBus eventBus;
    private IGameContext gameContext;
    private PipelineContext pipelineContext;
    private TriggerDetectionStage stage;

    @BeforeEach
    void setUp() {
        configManager = configReturningDefaults();
        eventBus = mock(IMusicEventBus.class);
        gameContext = mock(IGameContext.class);
        pipelineContext = new PipelineContext(eventBus, configManager, gameContext, "exec-1");
        stage = new TriggerDetectionStage(new CompositeTriggerDetector(configManager));
    }

    @Test
    @DisplayName("Should reject a null detector")
    void shouldRejectNullDetector() {
        assertThrows(NullPointerException.class, () -> new TriggerDetectionStage(null));
    }

    @Test
    @DisplayName("Should stop when the input context is null")
    void shouldStopWhenInputIsNull() {
        assertFalse(stage.canProcess(null));

        PipelineResult<IGameContext> result = stage.process(null, pipelineContext);

        assertTrue(result.shouldStop());
        verify(eventBus, never()).publish(any());
    }

    @Test
    @DisplayName("Should not start music on the first context")
    void shouldNotStartMusicOnFirstContext() {
        pipelineContext.setSharedData(DebounceFilterStage.SHARED_DATA_DEBOUNCE_RESULT, "first_context");
        pipelineContext.setSharedData(DebounceFilterStage.SHARED_DATA_DEBOUNCED_CHANGES, firingBossAndBiome());

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        assertTrue(pipelineContext.getSharedData(TriggerDetectionStage.SHARED_DATA_SELECTED_TRIGGER, ITrigger.class)
                == null);
        verify(eventBus, never()).publish(any(TriggerDetectedEvent.class));
    }

    @Test
    @DisplayName("Should stop when no filtered changes are present")
    void shouldStopWhenFilteredChangesAreMissing() {
        PipelineResult<IGameContext> missing = stage.process(gameContext, pipelineContext);
        assertTrue(missing.shouldStop());

        pipelineContext.setSharedData(DebounceFilterStage.SHARED_DATA_DEBOUNCED_CHANGES, new HashMap<>());
        PipelineResult<IGameContext> empty = stage.process(gameContext, pipelineContext);
        assertTrue(empty.shouldStop());
        verify(eventBus, never()).publish(any(TriggerDetectedEvent.class));
    }

    @Test
    @DisplayName("Should keep the boss trigger when biome also changes")
    void shouldKeepBossOverBiome() {
        pipelineContext.setSharedData(DebounceFilterStage.SHARED_DATA_DEBOUNCE_RESULT, "passed");
        pipelineContext.setSharedData(DebounceFilterStage.SHARED_DATA_DEBOUNCED_CHANGES, firingBossAndBiome());

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        assertEquals(gameContext, result.getData().orElseThrow());
        ITrigger selected = pipelineContext.getSharedData(
                TriggerDetectionStage.SHARED_DATA_SELECTED_TRIGGER, ITrigger.class);
        assertEquals(TriggerType.BOSS_PROXIMITY, selected.getType());
        assertEquals(100, selected.getPriority());

        TriggerDetectedEvent event = publishedTrigger();
        assertEquals(TriggerType.BOSS_PROXIMITY, event.getTrigger().getType());
        assertEquals(gameContext, event.getCurrentContext());
        assertEquals(1.0d, event.getTriggerStrength(), 0.0001d);
    }

    @Test
    @DisplayName("Should stay quiet for dawn to day and for combat ending")
    void shouldStayQuietForNonFiringChanges() {
        Map<String, PropertyChange> dawnToDay = new HashMap<>();
        dawnToDay.put("timeOfDay", change("timeOfDay", "dawn", "day"));
        pipelineContext.setSharedData(DebounceFilterStage.SHARED_DATA_DEBOUNCED_CHANGES, dawnToDay);

        assertTrue(stage.process(gameContext, pipelineContext).shouldStop());

        Map<String, PropertyChange> combatEnd = new HashMap<>();
        combatEnd.put("inCombat", change("inCombat", true, false));
        pipelineContext.setSharedData(DebounceFilterStage.SHARED_DATA_DEBOUNCED_CHANGES, combatEnd);

        assertTrue(stage.process(gameContext, pipelineContext).shouldStop());
        verify(eventBus, never()).publish(any(TriggerDetectedEvent.class));
    }

    @Test
    @DisplayName("Should publish a major time change")
    void shouldPublishMajorTimeChange() {
        Map<String, PropertyChange> dayToNight = new HashMap<>();
        dayToNight.put("timeOfDay", change("timeOfDay", "day", "night"));
        pipelineContext.setSharedData(DebounceFilterStage.SHARED_DATA_DEBOUNCED_CHANGES, dayToNight);

        assertTrue(stage.process(gameContext, pipelineContext).shouldContinue());
        assertEquals(TriggerType.TIME_CHANGE, publishedTrigger().getTrigger().getType());
    }

    @Test
    @DisplayName("Should stop when the only match has probability zero")
    void shouldStopWhenProbabilityIsZero() {
        stage = new TriggerDetectionStage(new CompositeTriggerDetector(
                configWith(MusicConfigDefaults.Triggers.BIOME_CHANGE_PROBABILITY, 0.0d)));
        Map<String, PropertyChange> biome = new HashMap<>();
        biome.put("biomeCategory", change("biomeCategory", BiomeCategory.FOREST, BiomeCategory.DESERT));
        pipelineContext.setSharedData(DebounceFilterStage.SHARED_DATA_DEBOUNCED_CHANGES, biome);

        assertTrue(stage.process(gameContext, pipelineContext).shouldStop());
        verify(eventBus, never()).publish(any(TriggerDetectedEvent.class));
    }

    @Test
    @DisplayName("Should publish a pipeline error when detection throws")
    void shouldPublishErrorWhenDetectionThrows() {
        stage = new TriggerDetectionStage(new ExplodingDetector(configManager));
        pipelineContext.setSharedData(DebounceFilterStage.SHARED_DATA_DEBOUNCED_CHANGES, firingBossAndBiome());

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.isError());
        verify(eventBus).publish(any(PipelineErrorEvent.class));
        verify(eventBus, never()).publish(any(TriggerDetectedEvent.class));
    }

    private TriggerDetectedEvent publishedTrigger() {
        ArgumentCaptor<MusicEvent> captor = ArgumentCaptor.forClass(MusicEvent.class);
        verify(eventBus, atLeastOnce()).publish(captor.capture());
        return captor.getAllValues().stream()
                .filter(TriggerDetectedEvent.class::isInstance)
                .map(TriggerDetectedEvent.class::cast)
                .findFirst()
                .orElseThrow();
    }

    private static Map<String, PropertyChange> firingBossAndBiome() {
        Map<String, PropertyChange> changes = new HashMap<>();
        changes.put("nearBoss", change("nearBoss", false, true));
        changes.put("biomeCategory", change("biomeCategory", BiomeCategory.FOREST, BiomeCategory.DESERT));
        return changes;
    }

    private static PropertyChange change(String property, Object previous, Object current) {
        return new PropertyChange(property, previous, current,
                IContextComparator.ChangeMagnitude.MAJOR, true);
    }

    @SuppressWarnings("unchecked")
    private static IConfigurationManager configReturningDefaults() {
        IConfigurationManager configManager = mock(IConfigurationManager.class);
        when(configManager.getConfig(any())).thenAnswer(invocation -> {
            ConfigPath<?> path = invocation.getArgument(0);
            return path.getDefaultValue();
        });
        return configManager;
    }

    @SuppressWarnings("unchecked")
    private static IConfigurationManager configWith(ConfigPath<?> override, Object value) {
        IConfigurationManager configManager = mock(IConfigurationManager.class);
        when(configManager.getConfig(any())).thenAnswer(invocation -> {
            ConfigPath<?> path = invocation.getArgument(0);
            if (override.equals(path)) {
                return value;
            }
            return path.getDefaultValue();
        });
        return configManager;
    }

    private static final class ExplodingDetector extends CompositeTriggerDetector {

        private ExplodingDetector(IConfigurationManager configManager) {
            super(configManager);
        }

        @Override
        public Optional<ITrigger> selectHighestPriority(Collection<ObservedChange> changes) {
            throw new IllegalStateException("detector failed");
        }
    }
}
