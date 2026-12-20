package com.kerkfleet.aimbientmusic.processing.stages;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.processing.context.ContextComparison;
import com.kerkfleet.aimbientmusic.processing.context.GameContext;
import com.kerkfleet.aimbientmusic.processing.context.IContextComparator;
import com.kerkfleet.aimbientmusic.processing.context.PropertyChange;
import com.kerkfleet.aimbientmusic.processing.pipeline.IPipelineStage;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineStageMetadata;
import com.kerkfleet.aimbientmusic.strategy.debouncing.DebounceStrategyManager;

/**
 * Pipeline stage that applies debouncing to context changes to prevent
 * excessive triggering.
 * 
 * This stage is the second step in the main algorithm pipeline and implements
 * Algorithm Lines 2-3: "Check for Triggering Change" debouncing component.
 * 
 * Key Behaviors:
 * - An unchanged context stops the pipeline
 * - A change still inside the debounce window keeps its previous baseline value
 * - Allowed changes advance the baseline and continue to trigger detection
 * - Filtered PropertyChange map stored in shared data for trigger detection
 * 
 * The stage applies different debouncing strategies to different types of
 * context changes:
 * - Biome changes: Time window debouncing
 * - Height band changes: Time window debouncing
 * - Combat changes: Time window debouncing
 * - Dimension changes: Time window debouncing
 * - Structure discovery: One-time per structure debouncing
 * - Health changes: Hysteresis debouncing
 * 
 * Algorithm Mapping:
 * - Algorithm Lines 2-3: Check for Triggering Change (debouncing component)
 * - Purpose: Filter out rapid changes and noise to prevent music spam
 * 
 * Input: IGameContext - Current validated game context
 * Output: IGameContext - Same context if debouncing passes
 * 
 * The stage stores its own state (last change times, discovered structures,
 * etc.) to implement the various debouncing strategies.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class DebounceFilterStage implements IPipelineStage<IGameContext, IGameContext> {

    private static final Logger LOGGER = LogManager.getLogger(DebounceFilterStage.class);

    // Shared data keys for inter-stage communication
    public static final String SHARED_DATA_DEBOUNCE_RESULT = "debounce.result";
    public static final String SHARED_DATA_DEBOUNCED_CHANGES = "debounce.filtered_changes";
    public static final String SHARED_DATA_DEBOUNCE_TIME = "debounce.time_ms";

    // Dependencies
    private final IContextComparator contextComparator;
    private final DebounceStrategyManager strategyManager;
    private final com.kerkfleet.aimbientmusic.state.IContextStateManager contextStateManager;

    /**
     * Creates a new DebounceFilterStage.
     * 
     * @param contextComparator   comparator for detecting context changes
     * @param strategyManager     manager for debouncing strategies
     * @param contextStateManager context state manager for accessing previous
     *                            context
     */
    public DebounceFilterStage(
            IContextComparator contextComparator,
            DebounceStrategyManager strategyManager,
            com.kerkfleet.aimbientmusic.state.IContextStateManager contextStateManager) {
        this.contextComparator = Objects.requireNonNull(contextComparator, "contextComparator cannot be null");
        this.strategyManager = Objects.requireNonNull(strategyManager, "strategyManager cannot be null");
        this.contextStateManager = Objects.requireNonNull(contextStateManager,
                "contextStateManager cannot be null");
    }

    @Override
    public PipelineResult<IGameContext> process(IGameContext input, PipelineContext context) {
        long startTime = System.currentTimeMillis();
        LOGGER.debug("Processing {} in {}", input, getStageName());

        try {
            // 1. Validate input
            if (!canProcess(input)) {
                String message = "Cannot process input: " + input;
                LOGGER.debug(LogSanitizer.sanitize(message));
                return PipelineResult.stop(message);
            }

            // 2. Get previous context from state layer
            IGameContext lastContext = contextStateManager.getPreviousContext();

            // 3. First context - always pass through
            if (lastContext == null) {
                LOGGER.debug("First context - passing through debouncing");

                // Update context in state layer
                contextStateManager.updateContext(input);

                long processingTime = System.currentTimeMillis() - startTime;
                context.setSharedData(SHARED_DATA_DEBOUNCE_RESULT, "first_context");
                context.setSharedData(SHARED_DATA_DEBOUNCE_TIME, processingTime);

                context.getEventBus().publish(new PipelineStageCompletedEvent(
                        getStageName(), true, "First context - no debouncing needed", processingTime));

                return PipelineResult.continueWith(input, "First context - no debouncing applied");
            }

            // 4. Compare contexts to detect changes
            ContextComparison comparison = contextComparator.compare(lastContext, input);

            if (!comparison.hasChanges()) {
                LOGGER.debug("Context unchanged - stopping pipeline");
                long processingTime = System.currentTimeMillis() - startTime;

                context.setSharedData(SHARED_DATA_DEBOUNCE_RESULT, "no_change");
                context.setSharedData(SHARED_DATA_DEBOUNCE_TIME, processingTime);

                context.getEventBus().publish(new PipelineStageCompletedEvent(
                        getStageName(), true, "Context unchanged", processingTime));

                return PipelineResult.stop(input, "Context unchanged");
            }

            // 5. Apply debouncing to each type of change
            Set<String> held = new HashSet<>();
            Map<String, PropertyChange> allowedChanges = applyDebouncing(comparison, input, context, held);
            boolean shouldContinue = !allowedChanges.isEmpty();

            // 6. Advance the baseline, but keep previous values for changes still inside
            // the debounce window so the next tick can see them.
            contextStateManager.updateContext(
                    baselineKeepingHeldChanges(lastContext, input, held));

            long processingTime = System.currentTimeMillis() - startTime;
            context.setSharedData(SHARED_DATA_DEBOUNCE_TIME, processingTime);

            if (!shouldContinue) {
                LOGGER.debug("Context changes debounced - stopping pipeline");

                context.setSharedData(SHARED_DATA_DEBOUNCE_RESULT, "debounced");

                context.getEventBus().publish(new PipelineStageCompletedEvent(
                        getStageName(), true, "Changes debounced - stopping pipeline", processingTime));

                return PipelineResult.stop(input, "Context changes debounced");
            }

            // 7. Debouncing passed - continue to trigger detection
            LOGGER.debug("Debouncing passed - continuing pipeline");
            context.setSharedData(SHARED_DATA_DEBOUNCE_RESULT, "passed");

            context.getEventBus().publish(new PipelineStageCompletedEvent(
                    getStageName(), true, "Debouncing passed", processingTime));

            return PipelineResult.continueWith(input, "Debouncing passed");

        } catch (Exception e) {
            LOGGER.error("Error in {}: {}", getStageName(), e.getMessage(), e);
            context.getEventBus().publish(new PipelineErrorEvent(getStageName(), e));
            return PipelineResult.error("Debounce filter failed: " + e.getMessage());
        }
    }

    /**
     * Applies debouncing logic to detected context changes using pluggable
     * strategies.
     * 
     * This method delegates to the DebounceStrategyManager which routes each
     * property change to the appropriate debouncing strategy (time window,
     * hysteresis, one-time, etc.).
     * 
     * Only processes trigger-worthy changes to avoid running TriggerDetectionStage
     * for insignificant changes (e.g., light level adjustments).
     * 
     * Stores filtered PropertyChange map in shared data for TriggerDetectionStage.
     * 
     * @param comparison the context comparison showing what changed
     * @param newContext the new context
     * @param context    the pipeline context for storing shared data
     * @return trigger-worthy changes that passed debouncing
     */
    private Map<String, PropertyChange> applyDebouncing(ContextComparison comparison, IGameContext newContext,
            PipelineContext context, Set<String> held) {
        long currentTime = System.currentTimeMillis();
        IGameContext previousContext = contextStateManager.getPreviousContext();

        // Track which properties passed debouncing
        Map<String, PropertyChange> allowedChanges = new HashMap<>();

        // Iterate through all changed properties and check each with appropriate
        // strategy
        for (String propertyName : comparison.getChangedPropertyNames()) {
            // Get the PropertyChange to check if it's trigger-worthy
            PropertyChange change = comparison.getPropertyChange(propertyName).orElse(null);
            if (change == null) {
                continue;
            }

            // Health recovery is not a music trigger, but hysteresis must see it.
            // Otherwise the critical flag stays set and a later drop never fires.
            boolean healthSample = "healthLevel".equals(propertyName);
            if (!change.isTriggerWorthy() && !healthSample) {
                LOGGER.debug("{} change ignored (not trigger-worthy)", propertyName);
                continue;
            }

            boolean allowed = strategyManager.shouldAllowChange(
                    propertyName, previousContext, newContext, currentTime);

            if (!allowed) {
                LOGGER.debug("{} change debounced by strategy", propertyName);
                held.add(propertyName);
                continue;
            }

            if (!change.isTriggerWorthy()) {
                LOGGER.debug("{} change updated hysteresis without a trigger", propertyName);
                continue;
            }

            LOGGER.debug("{} change allowed by debouncing strategy", propertyName);
            allowedChanges.put(propertyName, change);
        }

        // Always store filtered changes (even if empty) for consistency
        context.setSharedData(SHARED_DATA_DEBOUNCED_CHANGES, allowedChanges);

        return allowedChanges;
    }

    /**
     * Copies the current context and restores previous values for held properties.
     */
    private static IGameContext baselineKeepingHeldChanges(IGameContext previous, IGameContext current,
            Set<String> held) {
        if (previous == null || held.isEmpty()) {
            return current;
        }
        return GameContext.builder()
                .withBiomeCategory(biome(held, "biomeCategory", previous.getBiomeCategory(),
                        current.getBiomeCategory()))
                .withWeather(text(held, "weather", previous.getWeather(), current.getWeather()))
                .withTimeOfDay(text(held, "timeOfDay", previous.getTimeOfDay(), current.getTimeOfDay()))
                .withDimension(text(held, "dimension", previous.getDimension(), current.getDimension()))
                .withUnderground(flag(held, "underground", previous.isUnderground(), current.isUnderground()))
                .withCurrentActivity(text(held, "currentActivity", previous.getCurrentActivity(),
                        current.getCurrentActivity()))
                .withHeightBand(text(held, "heightBand", previous.getHeightBand(), current.getHeightBand()))
                .withNearbyStructure(held.contains("nearbyStructure")
                        ? previous.getNearbyStructure()
                        : current.getNearbyStructure())
                .withInCombat(flag(held, "inCombat", previous.isInCombat(), current.isInCombat()))
                .withNearBoss(flag(held, "nearBoss", previous.isNearBoss(), current.isNearBoss()))
                .withHealthLevel(text(held, "healthLevel", previous.getHealthLevel(), current.getHealthLevel()))
                .withHealthFraction(held.contains("healthLevel")
                        ? previous.getHealthFraction()
                        : current.getHealthFraction())
                .withNearbyMobCount(current.getNearbyMobCount())
                .withLightLevel(current.getLightLevel())
                .withEquipment(text(Set.of(), "equipment", null, current.getEquipment()))
                .withMounted(current.isMounted())
                .withTimestamp(current.getTimestamp())
                .build();
    }

    private static BiomeCategory biome(Set<String> held, String name, BiomeCategory previous, BiomeCategory current) {
        BiomeCategory chosen = held.contains(name) ? previous : current;
        return chosen != null ? chosen : BiomeCategory.UNKNOWN;
    }

    private static String text(Set<String> held, String name, String previous, String current) {
        String chosen = held.contains(name) ? previous : current;
        return chosen != null ? chosen : "unknown";
    }

    private static boolean flag(Set<String> held, String name, boolean previous, boolean current) {
        return held.contains(name) ? previous : current;
    }

    @Override
    public String getStageName() {
        return "DebounceFilterStage";
    }

    @Override
    public boolean canProcess(IGameContext input) {
        return input != null;
    }

    @Override
    public PipelineStageMetadata getMetadata() {
        return PipelineStageMetadata.builder()
                .withName(getStageName())
                .withDescription("Applies debouncing to context changes to prevent excessive triggering")
                .withAlgorithmMapping("Algorithm Lines 2-3", "Check for Triggering Change (debouncing component)")
                .withRequiredConfigs(
                        "strategies.debouncing.biome.window_seconds",
                        "strategies.debouncing.height_band.window_seconds",
                        "strategies.debouncing.combat.window_seconds",
                        "strategies.debouncing.dimension.window_seconds",
                        "strategies.debouncing.structure.type",
                        "strategies.debouncing.health.enter_threshold",
                        "strategies.debouncing.health.exit_threshold")
                .withPublishedEvents(
                        "PipelineStageCompletedEvent",
                        "PipelineErrorEvent")
                .withAsyncSupport(false)
                .withPriority(9)
                .build();
    }

    @Override
    public int getPriority() {
        return 9; // High priority - debouncing should happen immediately after validation
    }

    @Override
    public boolean supportsAsyncExecution() {
        return false; // Debouncing requires sequential processing for state consistency
    }

    /**
     * Resets all debouncing state.
     * Useful for testing or when resetting the music system.
     * 
     * Note: Context state is now managed by the state layer (IContextStateManager).
     * This method only resets the debouncing strategies.
     */
    public void resetState() {
        strategyManager.resetAll();
        LOGGER.info("Debounce filter state reset (strategies only)");
    }
}
