package com.kerkfleet.aimbientmusic.strategy.selection;

import java.util.List;

import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Strategy for choosing a new track or a saved track that resembles the
 * current context.
 *
 * Implementations receive the candidate list from the caller. They do not
 * read the filesystem or the network.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface ITrackSelectionStrategy {

    /**
     * Chooses generate or reuse for the current context.
     *
     * When {@code preferNew} is true the result is generate and the candidate
     * list is not searched. Otherwise the best saved track at or above the
     * configured minimum similarity is reused, and a weaker library falls
     * through to generate.
     *
     * @param context     current game context
     * @param candidates  saved tracks already loaded by the caller; null is
     *                    an empty library
     * @param preferNew   true when the new-track roll succeeded
     * @return the choice
     * @throws IllegalArgumentException if context is null
     */
    TrackSelectionResult select(IGameContext context, List<IAudioTrack> candidates, boolean preferNew);

    /**
     * Gets the name of this selection strategy.
     *
     * @return strategy name for logging and configuration
     */
    String getStrategyName();
}
