package com.kerkfleet.aimbientmusic.strategy.selection;

import java.util.Objects;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;

/**
 * Outcome of choosing a new track or a saved one.
 *
 * A reuse result always carries the chosen track. A generate result carries
 * no track. The similarity field is the best score that was considered, or
 * {@code 0} when no library was searched.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class TrackSelectionResult {

    /**
     * What the audio stage should do with this choice.
     */
    public enum Action {
        /** Generate a new track. */
        GENERATE,
        /** Play the selected saved track. */
        REUSE
    }

    private final Action action;
    private final IAudioTrack track;
    private final double similarity;
    private final String reason;

    private TrackSelectionResult(Action action, IAudioTrack track, double similarity, String reason) {
        this.action = Objects.requireNonNull(action, "action cannot be null");
        this.track = track;
        this.similarity = similarity;
        this.reason = reason == null ? "" : reason;
    }

    /**
     * Marks the play as a new generation.
     *
     * @param bestSimilarity highest saved-track score seen, or 0 when none
     * @param reason         human-readable explanation
     * @return generate result
     */
    public static TrackSelectionResult generate(double bestSimilarity, String reason) {
        double score = Double.isNaN(bestSimilarity) ? 0.0 : bestSimilarity;
        return new TrackSelectionResult(Action.GENERATE, null, score, reason);
    }

    /**
     * Marks the play as a reuse of a saved track.
     *
     * @param track      track to play
     * @param similarity similarity score of that track
     * @param reason     human-readable explanation
     * @return reuse result
     */
    public static TrackSelectionResult reuse(IAudioTrack track, double similarity, String reason) {
        Objects.requireNonNull(track, "track cannot be null");
        double score = Double.isNaN(similarity) ? 0.0 : similarity;
        return new TrackSelectionResult(Action.REUSE, track, score, reason);
    }

    /**
     * Gets the action the audio stage should take.
     *
     * @return generate or reuse
     */
    public Action getAction() {
        return action;
    }

    /**
     * Checks whether a new track should be generated.
     *
     * @return true when the action is generate
     */
    public boolean shouldGenerate() {
        return action == Action.GENERATE;
    }

    /**
     * Checks whether a saved track was chosen.
     *
     * @return true when the action is reuse
     */
    public boolean isReuse() {
        return action == Action.REUSE;
    }

    /**
     * Gets the saved track when this result reuses one.
     *
     * @return the track, or empty when generating
     */
    public Optional<IAudioTrack> getTrack() {
        return Optional.ofNullable(track);
    }

    /**
     * Gets the similarity score associated with this choice.
     *
     * @return score from 0.0 upward
     */
    public double getSimilarity() {
        return similarity;
    }

    /**
     * Gets the explanation for this choice.
     *
     * @return reason text, never null
     */
    public String getReason() {
        return reason;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null || getClass() != obj.getClass()) {
            return false;
        }
        TrackSelectionResult other = (TrackSelectionResult) obj;
        return Double.compare(other.similarity, similarity) == 0
                && action == other.action
                && Objects.equals(track, other.track)
                && Objects.equals(reason, other.reason);
    }

    @Override
    public int hashCode() {
        return Objects.hash(action, track, similarity, reason);
    }

    @Override
    public String toString() {
        return "TrackSelectionResult{action=" + action
                + ", similarity=" + similarity
                + ", track=" + (track == null ? "none" : track.getId())
                + ", reason='" + reason + "'}";
    }
}
