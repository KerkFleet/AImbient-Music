package com.kerkfleet.aimbientmusic.library.select;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Pure-Java library selector with weighted context matching, recency, and
 * score-weighted top-K picks.
 *
 * Untagged tracks (blank context fields) match as general ambient. Bucket
 * mismatch lowers the score and is excluded only when another candidate fits
 * the requested bucket. The last {@code N} plays are skipped when an
 * alternative scores above the minimum; otherwise {@code N} relaxes. Beyond
 * {@code N}, a smooth penalty decays over the last 20 plays.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class TrackSelector {

    /** Default last-N recency exclude window. */
    public static final int DEFAULT_RECENCY_N = 5;

    /** Default top-K pool size. */
    public static final int DEFAULT_TOP_K = 6;

    /** Inclusive lower bound for configurable K. */
    public static final int MIN_TOP_K = 5;

    /** Inclusive upper bound for configurable K. */
    public static final int MAX_TOP_K = 8;

    /** Default minimum score used when deciding whether recency can exclude. */
    public static final double DEFAULT_MIN_SCORE = 0.0;

    static final double NEUTRAL_MATCH = 0.55;
    static final double BUCKET_MISMATCH = 0.35;
    static final double MAX_RECENCY_PENALTY = 0.45;

    private static final double WEIGHT_DIMENSION = 0.12;
    private static final double WEIGHT_BIOME = 0.16;
    private static final double WEIGHT_UNDERGROUND = 0.10;
    private static final double WEIGHT_TIME = 0.10;
    private static final double WEIGHT_WEATHER = 0.10;
    private static final double WEIGHT_ACTIVITY = 0.10;
    private static final double WEIGHT_COMBAT = 0.10;
    private static final double WEIGHT_BOSS = 0.10;
    private static final double WEIGHT_STRUCTURE = 0.06;
    private static final double WEIGHT_BUCKET = 0.06;
    private static final double WEIGHT_TOTAL = WEIGHT_DIMENSION + WEIGHT_BIOME + WEIGHT_UNDERGROUND
            + WEIGHT_TIME + WEIGHT_WEATHER + WEIGHT_ACTIVITY + WEIGHT_COMBAT + WEIGHT_BOSS
            + WEIGHT_STRUCTURE + WEIGHT_BUCKET;

    private final Random random;
    private final int topK;
    private final int recencyN;
    private final double minScore;

    /**
     * Creates a selector with default K, N, and minimum score.
     *
     * @param random injected RNG so tests can fix the seed
     */
    public TrackSelector(Random random) {
        this(random, DEFAULT_TOP_K, DEFAULT_RECENCY_N, DEFAULT_MIN_SCORE);
    }

    /**
     * Creates a selector with explicit recency and top-K settings.
     *
     * @param random injected RNG
     * @param topK requested K, clamped to 5–8
     * @param recencyN last-N exclude window; values below 0 become 0
     * @param minScore minimum score for a recency alternative
     */
    public TrackSelector(Random random, int topK, int recencyN, double minScore) {
        this.random = Objects.requireNonNull(random, "random");
        this.topK = clampTopK(topK);
        this.recencyN = Math.max(0, recencyN);
        this.minScore = minScore;
    }

    /**
     * Configured top-K after clamping.
     *
     * @return K in 5–8
     */
    public int topK() {
        return topK;
    }

    /**
     * Configured last-N recency window.
     *
     * @return N
     */
    public int recencyN() {
        return recencyN;
    }

    /**
     * Selects a track for {@code request} from {@code candidates}.
     *
     * @param request context, bucket, and priority
     * @param candidates playable library tracks
     * @param recency in-memory play history
     * @return a chosen track, or empty when {@code candidates} is empty
     */
    public Optional<LibraryTrack> select(
            TrackRequest request,
            List<LibraryTrack> candidates,
            RecencyHistory recency) {
        Objects.requireNonNull(request, "request");
        RecencyHistory history = recency == null ? new RecencyHistory() : recency;
        List<LibraryTrack> pool = playable(candidates);
        if (pool.isEmpty()) {
            return Optional.empty();
        }
        pool = applyBucketFilter(request.lengthBucket(), pool);
        List<ScoredTrack> scored = scoreAll(request, pool);
        List<ScoredTrack> eligible = applyRecency(scored, history);
        if (eligible.isEmpty()) {
            return Optional.empty();
        }
        eligible.sort(RANKING);
        int limit = Math.min(topK, eligible.size());
        List<ScoredTrack> top = eligible.subList(0, limit);
        return Optional.of(pickWeighted(top).track);
    }

    /**
     * Weighted context and bucket score in {@code [0, 1]}.
     *
     * @param request selection request
     * @param track candidate track
     * @return match score before recency penalty
     */
    public double score(TrackRequest request, LibraryTrack track) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(track, "track");
        ContextFingerprint context = request.context();
        ContextFingerprint tags = track.tags();
        boolean untagged = isUntagged(tags);
        double matched = 0.0;
        matched += WEIGHT_DIMENSION * textScore(tags.dimension(), context.dimension(), untagged);
        matched += WEIGHT_BIOME * biomeScore(tags, context, untagged);
        matched += WEIGHT_UNDERGROUND * undergroundScore(tags, context, untagged);
        matched += WEIGHT_TIME * textScore(tags.timeOfDay(), context.timeOfDay(), untagged);
        matched += WEIGHT_WEATHER * textScore(tags.weather(), context.weather(), untagged);
        matched += WEIGHT_ACTIVITY * textScore(tags.activity(), context.activity(), untagged);
        matched += WEIGHT_COMBAT * combatScore(request, tags, untagged);
        matched += WEIGHT_BOSS * bossScore(request, tags, untagged);
        matched += WEIGHT_STRUCTURE * structureScore(tags, context, untagged);
        matched += WEIGHT_BUCKET * bucketScore(request.lengthBucket(), track.bucket());
        if (WEIGHT_TOTAL <= 0.0) {
            return 0.0;
        }
        double raw = matched / WEIGHT_TOTAL;
        if (raw < 0.0) {
            return 0.0;
        }
        if (raw > 1.0) {
            return 1.0;
        }
        return raw;
    }

    /**
     * Match score after the 20-play recency penalty.
     *
     * @param request selection request
     * @param track candidate track
     * @param recency in-memory play history
     * @return penalized score used for ranking and top-K weights
     */
    public double penalizedScore(TrackRequest request, LibraryTrack track, RecencyHistory recency) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(track, "track");
        RecencyHistory history = recency == null ? new RecencyHistory() : recency;
        return score(request, track) * recencyFactor(history.playsAgo(track.id()));
    }

    /**
     * Recency multiplier for a track last played {@code playsAgo} selections ago.
     *
     * Plays inside the last-{@code N} exclude window, never-played tracks, and
     * plays older than 20 keep a factor of 1. Ages 6–20 decay toward 1.
     *
     * @param playsAgo 1 when the track was the most recent play, or 0 when absent
     * @return multiplier in {@code (0, 1]}
     */
    double recencyFactor(int playsAgo) {
        if (playsAgo <= recencyN || playsAgo <= 0 || playsAgo > RecencyHistory.PENALTY_WINDOW) {
            return 1.0;
        }
        int span = RecencyHistory.PENALTY_WINDOW - recencyN;
        if (span <= 0) {
            return 1.0;
        }
        double remaining = RecencyHistory.PENALTY_WINDOW - playsAgo + 1;
        double penalty = MAX_RECENCY_PENALTY * (remaining / (double) RecencyHistory.PENALTY_WINDOW);
        double factor = 1.0 - penalty;
        return factor < 0.05 ? 0.05 : factor;
    }

    /**
     * True when tags are blank enough to count as untagged general ambient.
     *
     * @param tags track tags
     * @return true for neutral / untagged fingerprints
     */
    public static boolean isUntagged(ContextFingerprint tags) {
        if (tags == null) {
            return true;
        }
        return isBlank(tags.dimension())
                && isBlank(tags.biomeId())
                && (tags.biomeTags() == null || tags.biomeTags().isEmpty())
                && isBlank(tags.timeOfDay())
                && isBlank(tags.weather())
                && isBlank(tags.activity())
                && !tags.inCombat()
                && !tags.nearBoss()
                && isBlank(tags.structureId());
    }

    static int clampTopK(int topK) {
        if (topK < MIN_TOP_K) {
            return MIN_TOP_K;
        }
        if (topK > MAX_TOP_K) {
            return MAX_TOP_K;
        }
        return topK;
    }

    private List<ScoredTrack> scoreAll(TrackRequest request, List<LibraryTrack> pool) {
        List<ScoredTrack> scored = new ArrayList<>(pool.size());
        for (LibraryTrack track : pool) {
            scored.add(new ScoredTrack(track, score(request, track)));
        }
        return scored;
    }

    private List<ScoredTrack> applyRecency(List<ScoredTrack> scored, RecencyHistory history) {
        int window = recencyN;
        while (window >= 0) {
            List<ScoredTrack> kept = new ArrayList<>();
            boolean alternativeAboveMin = false;
            for (ScoredTrack candidate : scored) {
                if (history.isWithinLast(candidate.track.id(), window)) {
                    continue;
                }
                kept.add(candidate);
                if (candidate.score > minScore) {
                    alternativeAboveMin = true;
                }
            }
            if (alternativeAboveMin || window == 0) {
                return penalize(kept.isEmpty() ? scored : kept, history);
            }
            window--;
        }
        return penalize(scored, history);
    }

    private List<ScoredTrack> penalize(List<ScoredTrack> candidates, RecencyHistory history) {
        List<ScoredTrack> penalized = new ArrayList<>(candidates.size());
        for (ScoredTrack candidate : candidates) {
            int ago = history.playsAgo(candidate.track.id());
            double factor = recencyFactor(ago);
            penalized.add(new ScoredTrack(candidate.track, candidate.score * factor));
        }
        return penalized;
    }

    private ScoredTrack pickWeighted(List<ScoredTrack> top) {
        double total = 0.0;
        for (ScoredTrack candidate : top) {
            total += Math.max(0.0, candidate.score);
        }
        if (total <= 0.0) {
            return top.get(random.nextInt(top.size()));
        }
        double draw = random.nextDouble() * total;
        double cursor = 0.0;
        for (ScoredTrack candidate : top) {
            cursor += Math.max(0.0, candidate.score);
            if (draw <= cursor) {
                return candidate;
            }
        }
        return top.get(top.size() - 1);
    }

    private static List<LibraryTrack> playable(List<LibraryTrack> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        List<LibraryTrack> pool = new ArrayList<>();
        for (LibraryTrack track : candidates) {
            if (track != null && track.id() != null && !track.id().isBlank()) {
                pool.add(track);
            }
        }
        return pool;
    }

    private static List<LibraryTrack> applyBucketFilter(
            TrackLengthBucket requested, List<LibraryTrack> pool) {
        if (requested == null) {
            return pool;
        }
        boolean anyFits = false;
        for (LibraryTrack track : pool) {
            if (requested == track.bucket()) {
                anyFits = true;
                break;
            }
        }
        if (!anyFits) {
            return pool;
        }
        List<LibraryTrack> fitting = new ArrayList<>();
        for (LibraryTrack track : pool) {
            if (requested == track.bucket()) {
                fitting.add(track);
            }
        }
        return fitting;
    }

    private static double textScore(String tag, String requested, boolean untagged) {
        if (untagged || isBlank(tag)) {
            return NEUTRAL_MATCH;
        }
        if (isBlank(requested)) {
            return NEUTRAL_MATCH;
        }
        return AsciiText.equalsIgnoreCase(tag, requested) ? 1.0 : 0.0;
    }

    private static double biomeScore(
            ContextFingerprint tags, ContextFingerprint context, boolean untagged) {
        if (untagged) {
            return NEUTRAL_MATCH;
        }
        if (!isBlank(tags.biomeId()) && !isBlank(context.biomeId())
                && AsciiText.equalsIgnoreCase(tags.biomeId(), context.biomeId())) {
            return 1.0;
        }
        if (overlaps(tags.biomeTags(), context.biomeTags())) {
            return 0.85;
        }
        if (!isBlank(tags.biomeId()) && containsIgnoreCase(context.biomeTags(), tags.biomeId())) {
            return 0.85;
        }
        if (!isBlank(context.biomeId()) && containsIgnoreCase(tags.biomeTags(), context.biomeId())) {
            return 0.85;
        }
        if (isBlank(tags.biomeId()) && (tags.biomeTags() == null || tags.biomeTags().isEmpty())) {
            return NEUTRAL_MATCH;
        }
        return 0.0;
    }

    private static double undergroundScore(
            ContextFingerprint tags, ContextFingerprint context, boolean untagged) {
        if (untagged) {
            return NEUTRAL_MATCH;
        }
        return tags.underground() == context.underground() ? 1.0 : 0.0;
    }

    private static double combatScore(TrackRequest request, ContextFingerprint tags, boolean untagged) {
        boolean wanted = request.priority() == PlaybackPriority.COMBAT
                || request.context().inCombat();
        boolean tagged = tags.inCombat() || isCombatToken(tags.activity());
        if (untagged) {
            return wanted ? NEUTRAL_MATCH * 0.7 : NEUTRAL_MATCH;
        }
        if (wanted) {
            return tagged ? 1.0 : 0.15;
        }
        return tagged ? 0.25 : 1.0;
    }

    private static double bossScore(TrackRequest request, ContextFingerprint tags, boolean untagged) {
        boolean wanted = request.priority() == PlaybackPriority.BOSS
                || request.context().nearBoss();
        boolean tagged = tags.nearBoss() || isBossToken(tags.activity());
        if (untagged) {
            return wanted ? NEUTRAL_MATCH * 0.7 : NEUTRAL_MATCH;
        }
        if (wanted) {
            return tagged ? 1.0 : 0.10;
        }
        return tagged ? 0.20 : 1.0;
    }

    private static double structureScore(
            ContextFingerprint tags, ContextFingerprint context, boolean untagged) {
        if (untagged || isBlank(tags.structureId())) {
            return isBlank(context.structureId()) ? 1.0 : NEUTRAL_MATCH;
        }
        if (isBlank(context.structureId())) {
            return NEUTRAL_MATCH;
        }
        return AsciiText.equalsIgnoreCase(tags.structureId(), context.structureId()) ? 1.0 : 0.0;
    }

    private static double bucketScore(TrackLengthBucket requested, TrackLengthBucket actual) {
        if (requested == null || actual == null) {
            return NEUTRAL_MATCH;
        }
        return requested == actual ? 1.0 : BUCKET_MISMATCH;
    }

    private static boolean overlaps(Set<String> left, Set<String> right) {
        if (left == null || right == null || left.isEmpty() || right.isEmpty()) {
            return false;
        }
        for (String value : left) {
            if (containsIgnoreCase(right, value)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsIgnoreCase(Set<String> values, String needle) {
        if (values == null || isBlank(needle)) {
            return false;
        }
        for (String value : values) {
            if (AsciiText.equalsIgnoreCase(value, needle)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCombatToken(String activity) {
        return AsciiText.equalsIgnoreCase(activity, "combat");
    }

    private static boolean isBossToken(String activity) {
        return AsciiText.equalsIgnoreCase(activity, "boss");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static final Comparator<ScoredTrack> RANKING = Comparator
            .comparingDouble((ScoredTrack scored) -> scored.score)
            .reversed()
            .thenComparing(scored -> scored.track.id());

    private static final class ScoredTrack {
        private final LibraryTrack track;
        private final double score;

        private ScoredTrack(LibraryTrack track, double score) {
            this.track = track;
            this.score = score;
        }
    }
}
