package com.kerkfleet.aimbientmusic.processing.stages;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;
import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.FileManager;
import com.kerkfleet.aimbientmusic.processing.pipeline.IPipelineStage;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineStageMetadata;
import com.kerkfleet.aimbientmusic.strategy.selection.ITrackSelectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.selection.TrackSelectionResult;

/**
 * Pipeline stage that chooses a new track or a similar saved track.
 *
 * The new-versus-reuse flag is {@code probability.generate_new}. Saved tracks
 * arrive as {@code selection.candidates}, a {@code List} of {@link IAudioTrack}.
 * The choice is stored at {@code selection.result}.
 *
 * {@link FileManager} is accepted so wiring can pass the storage service.
 * This stage does not call it. Searching, saving, and loading audio are not
 * this stage's job.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class TrackSelectionStage implements IPipelineStage<IGameContext, IGameContext> {

    private static final Logger LOGGER = LogManager.getLogger(TrackSelectionStage.class);

    /** Saved tracks supplied by the caller. This stage does not load them. */
    public static final String SHARED_DATA_CANDIDATES = "selection.candidates";

    /** Shared data key for the {@link TrackSelectionResult}. */
    public static final String SHARED_DATA_RESULT = "selection.result";

    private final ITrackSelectionStrategy selectionStrategy;
    private final FileManager fileManager;

    /**
     * Creates the track selection stage.
     *
     * @param selectionStrategy similarity choice; receives the in-memory list
     * @param fileManager       storage service held for wiring; not invoked
     */
    public TrackSelectionStage(ITrackSelectionStrategy selectionStrategy, FileManager fileManager) {
        this.selectionStrategy = Objects.requireNonNull(selectionStrategy, "selectionStrategy cannot be null");
        this.fileManager = Objects.requireNonNull(fileManager, "fileManager cannot be null");
    }

    /**
     * Gets the file manager passed at construction.
     *
     * Callers that need tracks load them elsewhere and place the list in
     * shared data. This stage does not ask the file manager for tracks.
     *
     * @return the file manager instance
     */
    public FileManager getFileManager() {
        return fileManager;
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

            boolean preferNew = Boolean.TRUE.equals(
                    context.getSharedData(ProbabilityRollStage.SHARED_DATA_GENERATE_NEW, Boolean.class));
            List<IAudioTrack> candidates = readCandidates(context);
            TrackSelectionResult result = selectionStrategy.select(input, candidates, preferNew);
            context.setSharedData(SHARED_DATA_RESULT, result);

            String message = result.getReason();
            LOGGER.debug("Track selection: {}", result);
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
        return "TrackSelectionStage";
    }

    @Override
    public boolean canProcess(IGameContext input) {
        return input != null;
    }

    @Override
    public PipelineStageMetadata getMetadata() {
        return PipelineStageMetadata.builder()
                .withName(getStageName())
                .withDescription("Chooses a new track or a similar saved track without file access")
                .withAlgorithmMapping("Algorithm track selection", "New generation or weighted similarity reuse")
                .withPublishedEvents("PipelineStageCompletedEvent", "PipelineErrorEvent")
                .withAsyncSupport(false)
                .withPriority(70)
                .build();
    }

    @Override
    public int getPriority() {
        return 70;
    }

    private List<IAudioTrack> readCandidates(PipelineContext context) {
        List<?> raw = context.getSharedData(SHARED_DATA_CANDIDATES, List.class);
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        List<IAudioTrack> tracks = new ArrayList<>();
        for (Object item : raw) {
            if (item instanceof IAudioTrack track) {
                tracks.add(track);
            }
        }
        return tracks;
    }

    private void publishCompleted(PipelineContext context, boolean successful, String message, long startTime) {
        long elapsed = System.currentTimeMillis() - startTime;
        context.getEventBus().publish(new PipelineStageCompletedEvent(
                getStageName(), successful, message, elapsed));
    }
}
