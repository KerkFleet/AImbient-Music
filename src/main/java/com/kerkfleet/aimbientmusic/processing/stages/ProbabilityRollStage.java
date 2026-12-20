package com.kerkfleet.aimbientmusic.processing.stages;

import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;
import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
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
import com.kerkfleet.aimbientmusic.state.IContextStateManager;
import com.kerkfleet.aimbientmusic.state.IMusicStateManager;
import com.kerkfleet.aimbientmusic.state.MusicState;
import com.kerkfleet.aimbientmusic.strategy.cooldown.ICooldownStrategy;
import com.kerkfleet.aimbientmusic.strategy.probability.IProbabilityStrategy;

/**
 * Pipeline stage that rolls for playback and then for new-versus-reuse.
 *
 * Algorithm mapping: a trigger that reaches this stage resets context, then
 * rolls the trigger probability. A failed play roll stops and returns to the
 * idle state that matches the cooldown clock. A successful play roll then
 * rolls {@code track_selection.generation.new_generation_probability}
 * (default 0.3 on the configuration path) and stores the boolean at
 * {@code probability.generate_new}.
 *
 * The cooldown dependency is Slice 2's {@link ICooldownStrategy}. This stage
 * calls {@code isCooldownIncomplete()} only. It does not record the next
 * cooldown window.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class ProbabilityRollStage implements IPipelineStage<IGameContext, IGameContext> {

    private static final Logger LOGGER = LogManager.getLogger(ProbabilityRollStage.class);

    /** Shared data key for the trigger chosen by trigger detection. */
    public static final String SHARED_DATA_TRIGGER = "trigger.selected";

    /** Shared data key for the new-versus-reuse roll. Value is a {@link Boolean}. */
    public static final String SHARED_DATA_GENERATE_NEW = "probability.generate_new";

    static final String PLAY_ROLL_FAILED = "Play roll failed";
    static final String STARTING_ROLL = "Starting probability roll";
    static final String PLAY_ROLL_PASSED = "Play roll succeeded";

    private final IProbabilityStrategy probabilityStrategy;
    private final ICooldownStrategy cooldownStrategy;
    private final IContextStateManager contextStateManager;

    /**
     * Creates the probability stage.
     *
     * @param probabilityStrategy  playback and new-track rolls
     * @param cooldownStrategy     clock used to choose the idle state after a
     *                             failed play roll; only
     *                             {@code isCooldownIncomplete()} is called
     * @param contextStateManager  context reset once a trigger reaches this roll
     */
    public ProbabilityRollStage(
            IProbabilityStrategy probabilityStrategy,
            ICooldownStrategy cooldownStrategy,
            IContextStateManager contextStateManager) {
        this.probabilityStrategy = Objects.requireNonNull(probabilityStrategy,
                "probabilityStrategy cannot be null");
        this.cooldownStrategy = Objects.requireNonNull(cooldownStrategy, "cooldownStrategy cannot be null");
        this.contextStateManager = Objects.requireNonNull(contextStateManager,
                "contextStateManager cannot be null");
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

            ITrigger trigger = context.getSharedData(SHARED_DATA_TRIGGER, ITrigger.class);
            if (trigger == null) {
                String message = "No trigger selected";
                LOGGER.debug(LogSanitizer.sanitize(message));
                publishCompleted(context, false, message, startTime);
                return PipelineResult.stop(input, message);
            }

            enterRollingState(context);
            contextStateManager.resetContext();

            boolean play = probabilityStrategy.rollForPlayback(trigger.getProbability());
            LOGGER.debug("Play roll for {} probability {} -> {}",
                    trigger.getType(), trigger.getProbability(), play);
            if (!play) {
                MusicState idle = idleStateForClock();
                returnToIdle(context, idle);
                publishCompleted(context, false, PLAY_ROLL_FAILED, startTime);
                return PipelineResult.stop(input, PLAY_ROLL_FAILED);
            }

            double newTrackProbability = readNewGenerationProbability(context);
            boolean generateNew = probabilityStrategy.rollForNewGeneration(newTrackProbability);
            context.setSharedData(SHARED_DATA_GENERATE_NEW, Boolean.valueOf(generateNew));
            LOGGER.debug("New-track roll probability {} -> generate {}", newTrackProbability, generateNew);

            enterSelectingState(context);
            String message = generateNew
                    ? "Play roll passed; generate new track"
                    : "Play roll passed; reuse saved track";
            publishCompleted(context, true, message, startTime);
            return PipelineResult.continueWith(input, message);

        } catch (Exception e) {
            LOGGER.error("Error in {}: {}", getStageName(), e.getMessage(), e);
            context.getEventBus().publish(new PipelineErrorEvent(getStageName(), e));
            return PipelineResult.error("Processing failed: " + e.getMessage());
        }
    }

    @Override
    public String getStageName() {
        return "ProbabilityRollStage";
    }

    @Override
    public boolean canProcess(IGameContext input) {
        return input != null;
    }

    @Override
    public PipelineStageMetadata getMetadata() {
        return PipelineStageMetadata.builder()
                .withName(getStageName())
                .withDescription("Rolls trigger probability, then new-versus-reuse probability")
                .withAlgorithmMapping("Algorithm lines 20 and 22", "Probability roll for playback and generation")
                .withRequiredConfigs(
                        "music_system.strategies.track_selection.generation.new_generation_probability")
                .withPublishedEvents("PipelineStageCompletedEvent", "PipelineErrorEvent")
                .withAsyncSupport(false)
                .withPriority(60)
                .build();
    }

    @Override
    public int getPriority() {
        return 60;
    }

    private void enterRollingState(PipelineContext context) {
        IMusicStateManager states = context.getStateMachine();
        if (states == null) {
            return;
        }
        if (states.getCurrentState() == MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN) {
            boolean moved = states.transitionTo(MusicState.ACTIVE_EVALUATING_ROLLING_PROBABILITY, STARTING_ROLL);
            if (!moved) {
                LOGGER.warn("State machine rejected transition to rolling probability");
            }
        }
    }

    private void enterSelectingState(PipelineContext context) {
        IMusicStateManager states = context.getStateMachine();
        if (states == null) {
            return;
        }
        boolean moved = states.transitionTo(MusicState.ACTIVE_EVALUATING_SELECTING_TRACK, PLAY_ROLL_PASSED);
        if (!moved) {
            LOGGER.warn("State machine rejected transition to track selection");
        }
    }

    private void returnToIdle(PipelineContext context, MusicState idle) {
        IMusicStateManager states = context.getStateMachine();
        if (states == null) {
            LOGGER.debug("No state machine; failed play roll would return to {}", idle);
            return;
        }
        boolean moved = states.transitionTo(idle, PLAY_ROLL_FAILED);
        if (!moved) {
            LOGGER.warn("State machine rejected return to {} after a failed play roll", idle);
        }
    }

    /**
     * Chooses the idle state that matches the cooldown clock.
     *
     * {@code isCooldownIncomplete() == true} means the window is still running,
     * so the system returns to cooldown waiting. Otherwise it returns to
     * monitoring.
     */
    private MusicState idleStateForClock() {
        if (cooldownStrategy.isCooldownIncomplete()) {
            return MusicState.IDLE_COOLDOWN_WAITING;
        }
        return MusicState.IDLE_MONITORING;
    }

    private double readNewGenerationProbability(PipelineContext context) {
        ConfigPath<Double> path = MusicConfigDefaults.TrackSelection.NEW_GENERATION_PROBABILITY;
        double fallback = path.getDefaultValue() != null ? path.getDefaultValue() : Double.NaN;
        try {
            IConfigurationManager configManager = context.getConfigManager();
            if (configManager == null) {
                return fallback;
            }
            Double value = configManager.getConfig(path);
            if (value == null || value.isNaN()) {
                return fallback;
            }
            return value;
        } catch (RuntimeException ex) {
            LOGGER.debug("Using default new-generation probability {}: {}", fallback, ex.getMessage());
            return fallback;
        }
    }

    private void publishCompleted(PipelineContext context, boolean successful, String message, long startTime) {
        long elapsed = System.currentTimeMillis() - startTime;
        context.getEventBus().publish(new PipelineStageCompletedEvent(
                getStageName(), successful, message, elapsed));
    }
}
