package com.kerkfleet.aimbientmusic.processing.stages;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;
import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackAction;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.foundation.events.TrackPlaybackEvent;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.AudioEngine;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.FileManager;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.ServerConnector;
import com.kerkfleet.aimbientmusic.processing.pipeline.IPipelineStage;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineStageMetadata;
import com.kerkfleet.aimbientmusic.state.IMusicStateManager;
import com.kerkfleet.aimbientmusic.state.MusicState;
import com.kerkfleet.aimbientmusic.strategy.cooldown.ICooldownStrategy;
import com.kerkfleet.aimbientmusic.strategy.selection.ITrackSelectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.selection.TrackSelectionResult;

/**
 * Pipeline stage that plays a saved track or generated audio.
 *
 * Generation uses the injected {@link ServerConnector}. That connector is the
 * configured server when a URL and API key are set, and the local fixture
 * otherwise. A failed generation searches saved tracks through
 * {@link ITrackSelectionStrategy}. If that also fails, the stage logs,
 * starts the short failure cooldown, and stops in silence. It does not
 * record a successful play for that failure. A real playback still records
 * the play cooldown. A cancelled generation does not search or play.
 *
 * State order is generating or loading, then preparing, then playing.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class AudioProcessingStage implements IPipelineStage<IGameContext, IGameContext> {

    private static final Logger LOGGER = LogManager.getLogger(AudioProcessingStage.class);

    static final String PLAYED_SAVED = "Playing saved track";
    static final String PLAYED_GENERATED = "Playing generated track";
    static final String PLAYED_FALLBACK = "Playing similar saved track after generation failed";
    static final String SILENCE_MESSAGE =
            "Generation failed and no similar saved track is available";
    static final String GENERATION_CANCELLED = "Generation cancelled";
    static final String PLAYBACK_FAILED = "Playback failed; staying silent";
    static final String NO_SELECTION = "No track selection result";

    private static final String WAV_FORMAT = "wav";

    private final ServerConnector serverConnector;
    private final FileManager fileManager;
    private final AudioEngine audioEngine;
    private final ITrackSelectionStrategy selectionStrategy;
    private final ICooldownStrategy cooldownStrategy;

    /**
     * Creates the local audio stage.
     *
     * @param serverConnector   remote server or local fixture that returns audio bytes
     * @param fileManager       storage for generated tracks and the saved library
     * @param audioEngine       playback engine
     * @param selectionStrategy similarity search used only after generation fails
     * @param cooldownStrategy  clock recorded after a successful play
     */
    public AudioProcessingStage(
            ServerConnector serverConnector,
            FileManager fileManager,
            AudioEngine audioEngine,
            ITrackSelectionStrategy selectionStrategy,
            ICooldownStrategy cooldownStrategy) {
        this.serverConnector = Objects.requireNonNull(serverConnector, "serverConnector cannot be null");
        this.fileManager = Objects.requireNonNull(fileManager, "fileManager cannot be null");
        this.audioEngine = Objects.requireNonNull(audioEngine, "audioEngine cannot be null");
        this.selectionStrategy = Objects.requireNonNull(selectionStrategy, "selectionStrategy cannot be null");
        this.cooldownStrategy = Objects.requireNonNull(cooldownStrategy, "cooldownStrategy cannot be null");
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

            TrackSelectionResult selection = context.getSharedData(
                    TrackSelectionStage.SHARED_DATA_RESULT, TrackSelectionResult.class);
            if (selection == null) {
                LOGGER.debug(NO_SELECTION);
                returnToIdle(context, NO_SELECTION);
                publishCompleted(context, false, NO_SELECTION, startTime);
                return PipelineResult.stop(input, NO_SELECTION);
            }

            PlaybackPlan plan = resolveTrack(input, context, selection);
            if (plan.track == null) {
                if (plan.failureCooldown) {
                    recordGenerationFailure();
                }
                if (plan.cancelled) {
                    LOGGER.debug(LogSanitizer.sanitize(plan.message));
                } else {
                    LOGGER.error(LogSanitizer.sanitize(plan.message));
                }
                returnToIdle(context, plan.message);
                publishCompleted(context, false, plan.message, startTime);
                return PipelineResult.stop(input, plan.message);
            }

            move(context, MusicState.ACTIVE_PROCESSING_PREPARING_PLAYBACK, "Preparing playback");
            float volume = readVolume(context);
            long fadeMillis = readFadeMillis(context);
            boolean started = startPlayback(plan.track, volume, fadeMillis);
            if (!started) {
                LOGGER.error(PLAYBACK_FAILED);
                publishPlayback(context, plan.track, volume, fadeMillis, false, PLAYBACK_FAILED);
                returnToIdle(context, PLAYBACK_FAILED);
                publishCompleted(context, false, PLAYBACK_FAILED, startTime);
                return PipelineResult.stop(input, PLAYBACK_FAILED);
            }

            move(context, MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE, "Track playback started");
            publishPlayback(context, plan.track, volume, fadeMillis, true, null);
            recordPlay(input);
            LOGGER.debug(LogSanitizer.sanitize(plan.message));
            publishCompleted(context, true, plan.message, startTime);
            return PipelineResult.continueWith(input, plan.message);

        } catch (Exception e) {
            LOGGER.error("Error in {}: {}", getStageName(), e.getMessage(), e);
            context.getEventBus().publish(new PipelineErrorEvent(getStageName(), e));
            return PipelineResult.error("Processing failed: " + e.getMessage());
        }
    }

    @Override
    public String getStageName() {
        return "AudioProcessingStage";
    }

    @Override
    public boolean canProcess(IGameContext input) {
        return input != null;
    }

    @Override
    public PipelineStageMetadata getMetadata() {
        return PipelineStageMetadata.builder()
                .withName(getStageName())
                .withDescription("Plays a saved track or generated audio")
                .withAlgorithmMapping("Play Track", "Generate or load, then play")
                .withRequiredConfigs(
                        MusicConfigDefaults.Audio.VOLUME_MASTER.getPath(),
                        MusicConfigDefaults.Audio.VOLUME_MUSIC.getPath(),
                        MusicConfigDefaults.Audio.PLAYBACK_FADE_IN_DURATION.getPath())
                .withPublishedEvents(
                        "TrackPlaybackEvent",
                        "PipelineStageCompletedEvent",
                        "PipelineErrorEvent")
                .withAsyncSupport(false)
                .withPriority(80)
                .build();
    }

    @Override
    public int getPriority() {
        return 80;
    }

    @Override
    public boolean supportsAsyncExecution() {
        return false;
    }

    private PlaybackPlan resolveTrack(
            IGameContext input, PipelineContext context, TrackSelectionResult selection) {
        if (selection.isReuse()) {
            IAudioTrack saved = selection.getTrack().orElse(null);
            if (saved != null) {
                move(context, MusicState.ACTIVE_PROCESSING_LOADING_TRACK, "Loading saved track");
                return PlaybackPlan.ready(saved, PLAYED_SAVED);
            }
        }

        move(context, MusicState.ACTIVE_PROCESSING_GENERATING_TRACK, "Generating track");
        GeneratedAudio generated = generateAndSave(input);
        if (generated.cancelled) {
            return PlaybackPlan.cancelled(GENERATION_CANCELLED);
        }
        if (generated.track != null) {
            return PlaybackPlan.ready(generated.track, PLAYED_GENERATED);
        }

        IAudioTrack similar = findSimilar(input);
        if (similar != null) {
            LOGGER.debug(PLAYED_FALLBACK);
            return PlaybackPlan.ready(similar, PLAYED_FALLBACK);
        }
        return PlaybackPlan.failed(SILENCE_MESSAGE);
    }

    private GeneratedAudio generateAndSave(IGameContext context) {
        GeneratedAudio audio = requestGeneratedAudio(context);
        if (audio.cancelled || audio.bytes == null) {
            return audio;
        }
        try {
            String name = "generated-" + System.currentTimeMillis();
            CompletableFuture<IAudioTrack> saved = fileManager.saveTrack(audio.bytes, name, WAV_FORMAT, context);
            if (saved == null) {
                LOGGER.error("File manager returned no save result");
                return GeneratedAudio.failed();
            }
            IAudioTrack track = saved.join();
            if (track == null) {
                LOGGER.error("File manager saved no track");
                return GeneratedAudio.failed();
            }
            return GeneratedAudio.ready(track);
        } catch (IOException | RuntimeException ex) {
            LOGGER.error("Could not save generated track: {}", ex.getMessage(), ex);
            return GeneratedAudio.failed();
        }
    }

    private GeneratedAudio requestGeneratedAudio(IGameContext context) {
        try {
            int seconds = 1;
            try {
                seconds = serverConnector.getMaxTrackDuration();
            } catch (RuntimeException ex) {
                LOGGER.debug("Using a one-second generation request: {}", ex.getMessage());
            }
            if (seconds < 1) {
                seconds = 1;
            }
            CompletableFuture<byte[]> future = serverConnector.generateTrack(context, seconds);
            if (future == null) {
                LOGGER.error("Generation returned no audio future");
                return GeneratedAudio.failed();
            }
            byte[] audio = future.join();
            if (audio == null || audio.length == 0) {
                LOGGER.error("Generation returned empty audio");
                return GeneratedAudio.failed();
            }
            return GeneratedAudio.bytes(audio);
        } catch (CancellationException ex) {
            LOGGER.debug("Generation cancelled");
            return GeneratedAudio.cancelled();
        } catch (CompletionException ex) {
            if (isCancellation(ex)) {
                LOGGER.debug("Generation cancelled");
                return GeneratedAudio.cancelled();
            }
            LOGGER.error("Generation failed: {}", ex.getMessage(), ex);
            return GeneratedAudio.failed();
        } catch (RuntimeException ex) {
            if (isCancellation(ex)) {
                LOGGER.debug("Generation cancelled");
                return GeneratedAudio.cancelled();
            }
            LOGGER.error("Generation failed: {}", ex.getMessage(), ex);
            return GeneratedAudio.failed();
        }
    }

    private static boolean isCancellation(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof CancellationException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private IAudioTrack findSimilar(IGameContext context) {
        List<IAudioTrack> saved = loadSavedTracks();
        try {
            TrackSelectionResult similar = selectionStrategy.select(context, saved, false);
            if (similar != null && similar.isReuse()) {
                return similar.getTrack().orElse(null);
            }
            LOGGER.debug("No similar saved track: {}", similar == null ? "no result" : similar.getReason());
            return null;
        } catch (RuntimeException ex) {
            LOGGER.error("Similar-track search failed: {}", ex.getMessage(), ex);
            return null;
        }
    }

    private List<IAudioTrack> loadSavedTracks() {
        try {
            List<IAudioTrack> tracks = fileManager.loadAllTracks();
            if (tracks == null) {
                return List.of();
            }
            return tracks;
        } catch (RuntimeException ex) {
            LOGGER.error("Could not load saved tracks: {}", ex.getMessage(), ex);
            return List.of();
        }
    }

    private boolean startPlayback(IAudioTrack track, float volume, long fadeMillis) {
        try {
            CompletableFuture<Void> future = fadeMillis > 0L
                    ? audioEngine.fadeIn(track, fadeMillis, volume)
                    : audioEngine.play(track, volume, track.shouldLoop());
            if (future != null) {
                future.join();
            }
            return playbackStarted();
        } catch (RuntimeException ex) {
            LOGGER.error("Playback failed for {}: {}", track.getId(), ex.getMessage(), ex);
            return false;
        }
    }

    private boolean playbackStarted() {
        try {
            if (audioEngine.isPlaying()) {
                return true;
            }
            AudioEngine.PlaybackState state = audioEngine.getPlaybackState();
            return state != null && state.isActive();
        } catch (RuntimeException ex) {
            LOGGER.error("Could not read audio engine state: {}", ex.getMessage(), ex);
            return false;
        }
    }

    private void recordGenerationFailure() {
        try {
            cooldownStrategy.recordGenerationFailure(System.currentTimeMillis());
        } catch (RuntimeException ex) {
            LOGGER.error("Could not record failure cooldown: {}", ex.getMessage(), ex);
        }
    }

    private void recordPlay(IGameContext context) {
        try {
            boolean highActivity = context.isInCombat() || context.isNearBoss();
            cooldownStrategy.recordSuccessfulPlay(System.currentTimeMillis(), highActivity);
        } catch (RuntimeException ex) {
            LOGGER.error("Could not record cooldown after playback: {}", ex.getMessage(), ex);
        }
    }

    private void returnToIdle(PipelineContext context, String reason) {
        move(context, idleState(), reason);
    }

    private MusicState idleState() {
        try {
            if (cooldownStrategy.isCooldownIncomplete()) {
                return MusicState.IDLE_COOLDOWN_WAITING;
            }
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not read cooldown clock: {}", ex.getMessage());
        }
        return MusicState.IDLE_MONITORING;
    }

    private boolean move(PipelineContext context, MusicState target, String reason) {
        IMusicStateManager states = context.getStateMachine();
        if (states == null) {
            LOGGER.debug("No state machine; would enter {}", target);
            return true;
        }
        boolean moved = states.transitionTo(target, reason);
        if (!moved) {
            LOGGER.warn("State machine rejected transition to {}", target);
        }
        return moved;
    }

    private float readVolume(PipelineContext context) {
        double master = readDouble(context, MusicConfigDefaults.Audio.VOLUME_MASTER, 1.0);
        double music = readDouble(context, MusicConfigDefaults.Audio.VOLUME_MUSIC, 1.0);
        double value = master * music;
        if (Double.isNaN(value) || value < 0.0) {
            return 0.0f;
        }
        if (value > 1.0) {
            return 1.0f;
        }
        return (float) value;
    }

    private long readFadeMillis(PipelineContext context) {
        double seconds = readDouble(context, MusicConfigDefaults.Audio.PLAYBACK_FADE_IN_DURATION, 2.0);
        if (Double.isNaN(seconds) || seconds <= 0.0) {
            return 0L;
        }
        return Math.round(seconds * 1000.0);
    }

    private double readDouble(PipelineContext context, ConfigPath<Double> path, double hardFallback) {
        double fallback = path.getDefaultValue() == null ? hardFallback : path.getDefaultValue().doubleValue();
        try {
            IConfigurationManager configManager = context.getConfigManager();
            if (configManager == null) {
                return fallback;
            }
            Double value = configManager.getConfig(path);
            if (value == null || value.isNaN()) {
                return fallback;
            }
            return value.doubleValue();
        } catch (RuntimeException ex) {
            LOGGER.debug("Using default {}: {}", path.getPath(), ex.getMessage());
            return fallback;
        }
    }

    private void publishPlayback(
            PipelineContext context,
            IAudioTrack track,
            float volume,
            long fadeMillis,
            boolean successful,
            String errorMessage) {
        try {
            if (context.getEventBus() == null || track == null) {
                return;
            }
            PlaybackAction action = fadeMillis > 0L ? PlaybackAction.FADE_IN : PlaybackAction.PLAY;
            context.getEventBus().publish(
                    new TrackPlaybackEvent(track, action, volume, successful, errorMessage));
        } catch (RuntimeException ex) {
            LOGGER.error("Could not publish playback event: {}", ex.getMessage(), ex);
        }
    }

    private void publishCompleted(PipelineContext context, boolean successful, String message, long startTime) {
        if (context.getEventBus() == null) {
            return;
        }
        long elapsed = System.currentTimeMillis() - startTime;
        context.getEventBus().publish(new PipelineStageCompletedEvent(
                getStageName(), successful, message, elapsed));
    }

    private static final class PlaybackPlan {
        private final IAudioTrack track;
        private final String message;
        private final boolean failureCooldown;
        private final boolean cancelled;

        private PlaybackPlan(IAudioTrack track, String message, boolean failureCooldown, boolean cancelled) {
            this.track = track;
            this.message = message;
            this.failureCooldown = failureCooldown;
            this.cancelled = cancelled;
        }

        private static PlaybackPlan ready(IAudioTrack track, String message) {
            return new PlaybackPlan(track, message, false, false);
        }

        private static PlaybackPlan failed(String message) {
            return new PlaybackPlan(null, message, true, false);
        }

        private static PlaybackPlan cancelled(String message) {
            return new PlaybackPlan(null, message, false, true);
        }
    }

    private static final class GeneratedAudio {
        private final byte[] bytes;
        private final IAudioTrack track;
        private final boolean cancelled;

        private GeneratedAudio(byte[] bytes, IAudioTrack track, boolean cancelled) {
            this.bytes = bytes;
            this.track = track;
            this.cancelled = cancelled;
        }

        private static GeneratedAudio bytes(byte[] audio) {
            return new GeneratedAudio(audio, null, false);
        }

        private static GeneratedAudio ready(IAudioTrack track) {
            return new GeneratedAudio(null, track, false);
        }

        private static GeneratedAudio failed() {
            return new GeneratedAudio(null, null, false);
        }

        private static GeneratedAudio cancelled() {
            return new GeneratedAudio(null, null, true);
        }
    }
}
