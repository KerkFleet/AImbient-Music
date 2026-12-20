package com.kerkfleet.aimbientmusic.strategy.selection;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.List;
import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.StoredAudioTrack;

/**
 * Chooses a saved track by weighted context similarity.
 *
 * Weights and the minimum score come from
 * {@code music_system.strategies.track_selection.similarity}. The six
 * configured factors are biome, weather, time, activity, combat, and
 * dimension. Underground, height, structure, boss, and health are stored on
 * {@link StoredAudioTrack} and break ties when weighted scores match. They
 * do not change the weighted score, because those weights are not in the
 * configuration this slice is allowed to edit.
 *
 * Tracks that are not {@link StoredAudioTrack} use
 * {@link IAudioTrack#calculateCompatibility(IGameContext)}. This class does
 * not open files.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class SimilarityBasedTrackSelector implements ITrackSelectionStrategy {

    private static final Logger LOGGER = LogManager.getLogger(SimilarityBasedTrackSelector.class);

    private final IConfigurationManager configManager;

    /**
     * Creates a selector that reads similarity settings from configuration.
     *
     * @param configManager configuration manager for weights and the minimum
     *                      score
     */
    public SimilarityBasedTrackSelector(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
    }

    @Override
    public TrackSelectionResult select(IGameContext context, List<IAudioTrack> candidates, boolean preferNew) {
        Objects.requireNonNull(context, "context cannot be null");
        if (preferNew) {
            LOGGER.debug("New generation preferred; skipping saved-track search");
            return TrackSelectionResult.generate(0.0, "New generation preferred");
        }

        Weights weights = readWeights();
        double minimum = readMinimum();
        Candidate best = null;
        if (candidates != null) {
            for (IAudioTrack candidate : candidates) {
                if (candidate == null || !candidate.isAvailable()) {
                    continue;
                }
                Candidate scored = score(candidate, context, weights);
                if (best == null || scored.outranks(best)) {
                    best = scored;
                }
            }
        }

        if (best == null || best.score < minimum) {
            double observed = best == null ? 0.0 : best.score;
            LOGGER.debug("No saved track reached minimum similarity {} (best={})", minimum, observed);
            return TrackSelectionResult.generate(observed, "No saved track met minimum similarity");
        }

        LOGGER.debug("Reusing track {} at similarity {}", best.track.getId(), best.score);
        return TrackSelectionResult.reuse(best.track, best.score, "Reusing similar saved track");
    }

    @Override
    public String getStrategyName() {
        return "similarity_based";
    }

    private Candidate score(IAudioTrack track, IGameContext context, Weights weights) {
        double weighted;
        int extras;
        if (track instanceof StoredAudioTrack stored) {
            weighted = weights.score(stored, context);
            extras = extraMatches(stored, context);
        } else {
            weighted = clampUnit(track.calculateCompatibility(context));
            extras = 0;
        }
        return new Candidate(track, weighted, extras, track.getPriority());
    }

    private static int extraMatches(StoredAudioTrack track, IGameContext context) {
        int matches = 0;
        if (track.isUnderground() == context.isUnderground()) {
            matches++;
        }
        if (sameText(track.getHeightBand(), context.getHeightBand())) {
            matches++;
        }
        if (sameText(track.getNearbyStructure(), context.getNearbyStructure())) {
            matches++;
        }
        if (track.isNearBoss() == context.isNearBoss()) {
            matches++;
        }
        if (sameText(track.getHealthLevel(), context.getHealthLevel())) {
            matches++;
        }
        return matches;
    }

    private static boolean sameText(String left, String right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        return AsciiText.equalsIgnoreCase(left, right);
    }

    private static double clampUnit(double score) {
        if (Double.isNaN(score) || score < 0.0) {
            return 0.0;
        }
        if (score > 1.0) {
            return 1.0;
        }
        return score;
    }

    private Weights readWeights() {
        return new Weights(
                nonNegative(read(MusicConfigDefaults.TrackSelection.WEIGHT_BIOME)),
                nonNegative(read(MusicConfigDefaults.TrackSelection.WEIGHT_WEATHER)),
                nonNegative(read(MusicConfigDefaults.TrackSelection.WEIGHT_TIME)),
                nonNegative(read(MusicConfigDefaults.TrackSelection.WEIGHT_ACTIVITY)),
                nonNegative(read(MusicConfigDefaults.TrackSelection.WEIGHT_COMBAT)),
                nonNegative(read(MusicConfigDefaults.TrackSelection.WEIGHT_DIMENSION)));
    }

    private double readMinimum() {
        double minimum = read(MusicConfigDefaults.TrackSelection.MIN_SIMILARITY);
        if (Double.isNaN(minimum)) {
            Double fallback = MusicConfigDefaults.TrackSelection.MIN_SIMILARITY.getDefaultValue();
            minimum = fallback != null ? fallback : 0.7;
        }
        if (minimum < 0.0) {
            return 0.0;
        }
        if (minimum > 1.0) {
            return 1.0;
        }
        return minimum;
    }

    private double read(ConfigPath<Double> path) {
        try {
            Double value = configManager.getConfig(path);
            if (value != null && !value.isNaN()) {
                return value;
            }
        } catch (RuntimeException ex) {
            LOGGER.debug("Config {} unavailable, using default: {}", path.getPath(), ex.getMessage());
        }
        Double fallback = path.getDefaultValue();
        if (fallback != null && !fallback.isNaN()) {
            return fallback;
        }
        return 0.0;
    }

    private static double nonNegative(double value) {
        if (Double.isNaN(value) || value < 0.0) {
            return 0.0;
        }
        return value;
    }

    private static final class Weights {
        private final double biome;
        private final double weather;
        private final double time;
        private final double activity;
        private final double combat;
        private final double dimension;
        private final double total;

        private Weights(double biome, double weather, double time, double activity,
                double combat, double dimension) {
            this.biome = biome;
            this.weather = weather;
            this.time = time;
            this.activity = activity;
            this.combat = combat;
            this.dimension = dimension;
            this.total = biome + weather + time + activity + combat + dimension;
        }

        private double score(StoredAudioTrack track, IGameContext context) {
            if (total <= 0.0) {
                return 0.0;
            }
            double matched = 0.0;
            if (Objects.equals(track.getBiomeCategory(), context.getBiomeCategory())) {
                matched += biome;
            }
            if (sameText(track.getWeather(), context.getWeather())) {
                matched += weather;
            }
            if (sameText(track.getTimeOfDay(), context.getTimeOfDay())) {
                matched += time;
            }
            if (sameText(track.getCurrentActivity(), context.getCurrentActivity())) {
                matched += activity;
            }
            if (track.isInCombat() == context.isInCombat()) {
                matched += combat;
            }
            if (sameText(track.getDimension(), context.getDimension())) {
                matched += dimension;
            }
            return matched / total;
        }
    }

    private static final class Candidate {
        private final IAudioTrack track;
        private final double score;
        private final int extras;
        private final int priority;

        private Candidate(IAudioTrack track, double score, int extras, int priority) {
            this.track = track;
            this.score = score;
            this.extras = extras;
            this.priority = priority;
        }

        private boolean outranks(Candidate other) {
            int byScore = Double.compare(score, other.score);
            if (byScore != 0) {
                return byScore > 0;
            }
            if (extras != other.extras) {
                return extras > other.extras;
            }
            return priority > other.priority;
        }
    }
}
