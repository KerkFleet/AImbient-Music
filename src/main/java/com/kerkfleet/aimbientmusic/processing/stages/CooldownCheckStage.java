package com.kerkfleet.aimbientmusic.processing.stages;

import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.ITrigger;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.processing.pipeline.IPipelineStage;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineStageMetadata;
import com.kerkfleet.aimbientmusic.state.IMusicStateManager;
import com.kerkfleet.aimbientmusic.state.MusicState;
import com.kerkfleet.aimbientmusic.strategy.cooldown.ICooldownStrategy;

/**
 * Pipeline stage that applies the cooldown timer and preemption rules.
 *
 * An incomplete window blocks a non-preemptive trigger and restores
 * {@link MusicState#IDLE_COOLDOWN_WAITING}. A preemptive trigger continues
 * without changing the window. The next window is not recorded here; callers
 * record it only after a successful play.
 *
 * Preemption uses {@link ITrigger#isPreemptive()} and
 * {@link MusicConfigDefaults.StateManagement#ALLOW_PREEMPTION}.
 * {@link ICooldownStrategy#hasCooldownDeadlinePassed()} reports when
 * cooldown waiting may return to monitoring. Wiring performs that transition.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class CooldownCheckStage implements IPipelineStage<IGameContext, IGameContext> {

    private static final Logger LOGGER = LogManager.getLogger(CooldownCheckStage.class);

    /** Shared data key for the trigger chosen by trigger detection. */
    public static final String SHARED_DATA_SELECTED_TRIGGER = "trigger.selected";

    /** Shared data key: true when the cooldown clock allows playback. */
    public static final String SHARED_DATA_COMPLETE = "cooldown.complete";

    /** Shared data key: true when an incomplete window was bypassed. */
    public static final String SHARED_DATA_PREEMPTED = "cooldown.preempted";

    /** Shared data key: remaining cooldown in milliseconds. */
    public static final String SHARED_DATA_REMAINING_MILLIS = "cooldown.remaining.millis";

    /** Shared data key: remaining cooldown in whole seconds. */
    public static final String SHARED_DATA_REMAINING_SECONDS = "cooldown.remaining.seconds";

    /** Reason used when an incomplete window sends evaluation back to cooldown. */
    public static final String BLOCKED_REASON = "Cooldown incomplete for non-preemptive trigger";

    /** Reason used when a missing trigger restores an active cooldown. */
    public static final String MISSING_TRIGGER_COOLDOWN_REASON =
            "No trigger selected; restoring cooldown";

    /** Reason used when a missing trigger leaves evaluation for monitoring. */
    public static final String MISSING_TRIGGER_MONITORING_REASON =
            "No trigger selected; returning to monitoring";

    private final ICooldownStrategy cooldown;

    /**
     * Creates a cooldown check stage.
     *
     * @param cooldown strategy that owns the cooldown clock
     */
    public CooldownCheckStage(ICooldownStrategy cooldown) {
        this.cooldown = Objects.requireNonNull(cooldown, "cooldown cannot be null");
    }

    @Override
    public PipelineResult<IGameContext> process(IGameContext input, PipelineContext context) {
        Objects.requireNonNull(context, "context cannot be null");
        long startTime = System.currentTimeMillis();
        LOGGER.debug("Processing {} in {}", input, getStageName());

        try {
            if (!canProcess(input)) {
                String message = "Cannot process input: " + input;
                LOGGER.debug(LogSanitizer.sanitize(message));
                return PipelineResult.stop(message);
            }

            long now = System.currentTimeMillis();
            boolean complete = cooldown.isCooldownComplete(now);
            long remaining = complete ? 0L : Math.max(0L, cooldown.getRemainingMillis(now));
            storeClock(context, complete, false, remaining);

            ITrigger trigger = context.getSharedData(SHARED_DATA_SELECTED_TRIGGER, ITrigger.class);
            if (trigger == null) {
                String message = "No trigger selected";
                LOGGER.debug(LogSanitizer.sanitize(message));
                restoreForMissingTrigger(context, !complete);
                publishCompleted(context, false, message, startTime);
                return PipelineResult.stop(input, message);
            }

            if (complete) {
                String message = "Cooldown complete";
                LOGGER.debug(LogSanitizer.sanitize(message));
                publishCompleted(context, true, message, startTime);
                return PipelineResult.continueWith(input, message);
            }

            if (shouldPreempt(trigger, context)) {
                String message = "Cooldown incomplete; preemptive trigger continues";
                LOGGER.debug(LogSanitizer.sanitize(message));
                storeClock(context, false, true, remaining);
                publishCompleted(context, true, message, startTime);
                return PipelineResult.continueWith(input, message);
            }

            LOGGER.debug(BLOCKED_REASON);
            restoreCooldownWaiting(context);
            publishCompleted(context, false, BLOCKED_REASON, startTime);
            return PipelineResult.stop(input, BLOCKED_REASON);

        } catch (Exception e) {
            LOGGER.error("Error in {}: {}", getStageName(), e.getMessage(), e);
            publishError(context, e);
            return PipelineResult.error("Processing failed: " + e.getMessage());
        }
    }

    @Override
    public String getStageName() {
        return "CooldownCheckStage";
    }

    @Override
    public boolean canProcess(IGameContext input) {
        return input != null;
    }

    @Override
    public PipelineStageMetadata getMetadata() {
        return PipelineStageMetadata.builder()
                .withName(getStageName())
                .withDescription("Blocks non-preemptive triggers while the cooldown window is active")
                .withAlgorithmMapping("Algorithm lines 4-19",
                        "Incomplete cooldown blocks unless the trigger is preemptive")
                .withRequiredConfigs(
                        MusicConfigDefaults.Cooldown.FREQUENCY_SETTING.getPath(),
                        MusicConfigDefaults.Cooldown.FREQUENCY_RARE.getPath(),
                        MusicConfigDefaults.Cooldown.FREQUENCY_NORMAL.getPath(),
                        MusicConfigDefaults.Cooldown.FREQUENCY_FREQUENT.getPath(),
                        MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION.getPath())
                .withPublishedEvents(
                        "PipelineStageCompletedEvent",
                        "PipelineErrorEvent")
                .withAsyncSupport(false)
                .withPriority(50)
                .build();
    }

    @Override
    public int getPriority() {
        return 50;
    }

    @Override
    public boolean supportsAsyncExecution() {
        return false;
    }

    /**
     * Gets the cooldown strategy used by this stage.
     *
     * @return cooldown strategy
     */
    public ICooldownStrategy getCooldownStrategy() {
        return cooldown;
    }

    private boolean shouldPreempt(ITrigger trigger, PipelineContext context) {
        if (!trigger.isPreemptive()) {
            LOGGER.debug("Trigger is not preemptive: {}", trigger.getDescription());
            return false;
        }
        if (!isPreemptionAllowed(context)) {
            LOGGER.debug("Trigger is preemptive but allow_preemption is false: {}", trigger.getDescription());
            return false;
        }
        return true;
    }

    private boolean isPreemptionAllowed(PipelineContext context) {
        IConfigurationManager configManager = context.getConfigManager();
        if (configManager == null) {
            return defaultAllowPreemption();
        }
        try {
            Boolean allowed = configManager.getConfig(MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION);
            if (allowed == null) {
                return defaultAllowPreemption();
            }
            return allowed.booleanValue();
        } catch (RuntimeException ex) {
            LOGGER.warn("Could not read allow_preemption, using default: {}", ex.getMessage());
            return defaultAllowPreemption();
        }
    }

    private static boolean defaultAllowPreemption() {
        Boolean defaultValue = MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION.getDefaultValue();
        return defaultValue == null || defaultValue.booleanValue();
    }

    private void restoreCooldownWaiting(PipelineContext context) {
        IMusicStateManager stateMachine = context.getStateMachine();
        if (stateMachine == null) {
            LOGGER.warn("Cannot restore cooldown; state machine is not set");
            return;
        }
        MusicState current = stateMachine.getCurrentState();
        if (current != null && (current.isPlaying() || current.isAudioProcessing())) {
            LOGGER.debug("Leaving state {} unchanged after cooldown block", current);
            return;
        }
        boolean moved = stateMachine.transitionTo(MusicState.IDLE_COOLDOWN_WAITING, BLOCKED_REASON);
        if (!moved) {
            LOGGER.warn("Failed to restore {} from {}", MusicState.IDLE_COOLDOWN_WAITING, current);
        }
    }

    private void restoreForMissingTrigger(PipelineContext context, boolean cooldownStillRunning) {
        IMusicStateManager stateMachine = context.getStateMachine();
        if (stateMachine == null) {
            return;
        }
        MusicState current = stateMachine.getCurrentState();
        if (current == null || !current.isEvaluating()) {
            return;
        }
        MusicState target = cooldownStillRunning
                ? MusicState.IDLE_COOLDOWN_WAITING
                : MusicState.IDLE_MONITORING;
        String reason = cooldownStillRunning
                ? MISSING_TRIGGER_COOLDOWN_REASON
                : MISSING_TRIGGER_MONITORING_REASON;
        boolean moved = stateMachine.transitionTo(target, reason);
        if (!moved) {
            LOGGER.warn("Failed to leave evaluating state {} for {}", current, target);
        }
    }

    private static void storeClock(PipelineContext context, boolean complete, boolean preempted, long remainingMillis) {
        context.setSharedData(SHARED_DATA_COMPLETE, Boolean.valueOf(complete));
        context.setSharedData(SHARED_DATA_PREEMPTED, Boolean.valueOf(preempted));
        context.setSharedData(SHARED_DATA_REMAINING_MILLIS, Long.valueOf(remainingMillis));
        context.setSharedData(SHARED_DATA_REMAINING_SECONDS, Long.valueOf(remainingMillis / 1000L));
    }

    private void publishCompleted(PipelineContext context, boolean successful, String message, long startTime) {
        if (context.getEventBus() == null) {
            return;
        }
        long processingTime = System.currentTimeMillis() - startTime;
        context.getEventBus().publish(new PipelineStageCompletedEvent(
                getStageName(), successful, message, processingTime));
    }

    private void publishError(PipelineContext context, Exception exception) {
        if (context.getEventBus() == null) {
            return;
        }
        context.getEventBus().publish(new PipelineErrorEvent(getStageName(), exception));
    }
}
