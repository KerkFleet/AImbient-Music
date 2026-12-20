package com.kerkfleet.aimbientmusic.processing.stages;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.ITrigger;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.foundation.events.TriggerDetectedEvent;
import com.kerkfleet.aimbientmusic.processing.context.PropertyChange;
import com.kerkfleet.aimbientmusic.processing.pipeline.IPipelineStage;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineStageMetadata;
import com.kerkfleet.aimbientmusic.strategy.triggers.CompositeTriggerDetector;
import com.kerkfleet.aimbientmusic.strategy.triggers.ObservedChange;

/**
 * Pipeline stage that chooses at most one trigger from debounced changes.
 *
 * Reads {@code debounce.filtered_changes} as produced by
 * {@link DebounceFilterStage}. The first context has no filtered-change map
 * and does not start music. When several changes qualify, the highest
 * priority trigger is stored under {@code trigger.selected} and published
 * as a {@link TriggerDetectedEvent}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class TriggerDetectionStage implements IPipelineStage<IGameContext, IGameContext> {

    private static final Logger LOGGER = LogManager.getLogger(TriggerDetectionStage.class);

    /**
     * Shared-data key for the trigger chosen this tick.
     */
    public static final String SHARED_DATA_SELECTED_TRIGGER = "trigger.selected";

    private final CompositeTriggerDetector detector;

    /**
     * Creates the stage.
     *
     * @param detector composite built from {@code IConfigurationManager}
     */
    public TriggerDetectionStage(CompositeTriggerDetector detector) {
        this.detector = Objects.requireNonNull(detector, "detector cannot be null");
    }

    @Override
    public PipelineResult<IGameContext> process(IGameContext input, PipelineContext context) {
        long startTime = System.currentTimeMillis();
        LOGGER.debug("Processing {} in {}", input, getStageName());

        try {
            if (!canProcess(input)) {
                String message = "Cannot process input: " + input;
                LOGGER.debug(LogSanitizer.sanitize(message));
                return PipelineResult.stop(message);
            }

            String debounceResult = context.getSharedData(
                    DebounceFilterStage.SHARED_DATA_DEBOUNCE_RESULT, String.class);
            if ("first_context".equals(debounceResult)) {
                return finishQuiet(input, context, startTime,
                        "First context - no triggering change");
            }

            Map<?, ?> filtered = context.getSharedData(
                    DebounceFilterStage.SHARED_DATA_DEBOUNCED_CHANGES, Map.class);
            if (filtered == null || filtered.isEmpty()) {
                return finishQuiet(input, context, startTime, "No triggering change");
            }

            Optional<ITrigger> selected = detector.selectHighestPriority(toObservedChanges(filtered));
            if (selected.isEmpty()) {
                return finishQuiet(input, context, startTime, "No triggering change");
            }

            ITrigger trigger = selected.get();
            context.setSharedData(SHARED_DATA_SELECTED_TRIGGER, trigger);
            context.getEventBus().publish(new TriggerDetectedEvent(
                    trigger,
                    input,
                    null,
                    trigger.getStrength()));

            long processingTime = System.currentTimeMillis() - startTime;
            String message = "Trigger detected: " + trigger.getType();
            LOGGER.debug("Selected {} priority {} preemptive {}",
                    trigger.getType(), trigger.getPriority(), trigger.isPreemptive());

            context.getEventBus().publish(new PipelineStageCompletedEvent(
                    getStageName(), true, message, processingTime));
            return PipelineResult.continueWith(input, message);

        } catch (Exception e) {
            LOGGER.error("Error in {}: {}", getStageName(), e.getMessage(), e);
            context.getEventBus().publish(new PipelineErrorEvent(getStageName(), e));
            return PipelineResult.error("Trigger detection failed: " + e.getMessage());
        }
    }

    @Override
    public String getStageName() {
        return "TriggerDetectionStage";
    }

    @Override
    public boolean canProcess(IGameContext input) {
        return input != null;
    }

    @Override
    public PipelineStageMetadata getMetadata() {
        return PipelineStageMetadata.builder()
                .withName(getStageName())
                .withDescription("Selects the highest-priority trigger from debounced context changes")
                .withAlgorithmMapping("Algorithm Lines 2-3", "Check for Triggering Change")
                .withRequiredConfigs(
                        "triggers.boss_proximity.probability",
                        "triggers.combat_start.probability",
                        "triggers.critical_health.probability",
                        "triggers.dimension_change.probability",
                        "triggers.structure_discovery.probability",
                        "triggers.biome_change.probability",
                        "triggers.height_change.probability",
                        "triggers.weather_change.probability",
                        "triggers.time_change.probability")
                .withPublishedEvents(
                        "TriggerDetectedEvent",
                        "PipelineStageCompletedEvent",
                        "PipelineErrorEvent")
                .withAsyncSupport(false)
                .withPriority(8)
                .build();
    }

    @Override
    public int getPriority() {
        return 8;
    }

    @Override
    public boolean supportsAsyncExecution() {
        return false;
    }

    private PipelineResult<IGameContext> finishQuiet(
            IGameContext input, PipelineContext context, long startTime, String message) {
        LOGGER.debug(LogSanitizer.sanitize(message));
        long processingTime = System.currentTimeMillis() - startTime;
        context.getEventBus().publish(new PipelineStageCompletedEvent(
                getStageName(), true, message, processingTime));
        return PipelineResult.stop(input, message);
    }

    private static List<ObservedChange> toObservedChanges(Map<?, ?> filtered) {
        List<ObservedChange> observed = new ArrayList<>();
        for (Object value : filtered.values()) {
            if (!(value instanceof PropertyChange)) {
                continue;
            }
            PropertyChange change = (PropertyChange) value;
            observed.add(new ObservedChange(
                    change.getPropertyName(),
                    change.getOldValue().orElse(null),
                    change.getNewValue().orElse(null)));
        }
        return observed;
    }
}
