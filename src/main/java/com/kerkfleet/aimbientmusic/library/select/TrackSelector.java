package com.kerkfleet.aimbientmusic.library.select;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Pure-Java library selector with hard lanes, a 4-rung specificity ladder,
 * recency, and score-weighted top-K picks.
 *
 * Candidates outside the request lane are never eligible. Inside the lane,
 * the best rung that has an eligible candidate is used. Rungs 1-3 exclude a
 * different environment. Untagged tracks match as general ambient on rung 4.
 * The last {@code N} plays are skipped when an alternative remains; otherwise
 * {@code N} relaxes. Beyond {@code N}, a smooth penalty decays over the last
 * 20 plays.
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

    static final double MAX_RECENCY_PENALTY = 0.45;

    static final double DRAW_WEIGHT_FLOOR = 0.10;

    private static final double RUNG1_BASE = 0.82;
    private static final double RUNG2_BASE = 0.58;
    private static final double RUNG2_OVERLAP = 0.06;
    private static final double RUNG3_BASE = 0.40;
    private static final double RUNG4_BASE = 0.18;
    private static final double TIE_TIME = 0.025;
    private static final double TIE_WEATHER = 0.025;
    private static final double TIE_BUCKET = 0.025;
    private static final double TIE_ACTIVITY = 0.025;
    private static final double TIE_FLAG = 0.012;
    private static final double TIE_TEMPERATURE = 0.012;
    private static final double TEMPERATURE_CLOSE = 0.15;

    private final Random random;
    private final int topK;
    private final int recencyN;
    private OptionalInt lastSelectionRung = OptionalInt.empty();

    /**
     * Creates a selector with default K and N.
     *
     * @param random injected RNG so tests can fix the seed
     */
    public TrackSelector(Random random) {
        this(random, DEFAULT_TOP_K, DEFAULT_RECENCY_N);
    }

    /**
     * Creates a selector with explicit recency and top-K settings.
     *
     * @param random injected RNG
     * @param topK requested K, clamped to 5–8
     * @param recencyN last-N exclude window; values below 0 become 0
     */
    public TrackSelector(Random random, int topK, int recencyN) {
        this.random = Objects.requireNonNull(random, "random");
        this.topK = clampTopK(topK);
        this.recencyN = Math.max(0, recencyN);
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
     * Rung of the last {@link #select} call, or empty when that call was a
     * no-match.
     *
     * @return 1-4, or empty for no-match
     */
    public OptionalInt lastSelectionRung() {
        return lastSelectionRung;
    }

    /**
     * Records a no-match after a later fallback also found nothing playable.
     */
    public void noteNoMatch() {
        lastSelectionRung = OptionalInt.empty();
    }

    /**
     * Selects a track for {@code request} from {@code candidates}.
     *
     * @param request context, bucket, and priority
     * @param candidates playable library tracks
     * @param recency in-memory play history
     * @return a chosen track, or empty when no in-lane candidate exists
     */
    public Optional<LibraryTrack> select(
            TrackRequest request,
            List<LibraryTrack> candidates,
            RecencyHistory recency) {
        Objects.requireNonNull(request, "request");
        RecencyHistory history = recency == null ? new RecencyHistory() : recency;
        List<LibraryTrack> pool = inLane(request, playable(candidates));
        if (pool.isEmpty()) {
            lastSelectionRung = OptionalInt.empty();
            return Optional.empty();
        }
        int rung = bestRung(request, pool);
        if (rung == 0) {
            lastSelectionRung = OptionalInt.empty();
            return Optional.empty();
        }
        List<LibraryTrack> onRung = onRung(request, pool, rung);
        List<ScoredTrack> scored = scoreAll(request, onRung, rung);
        List<ScoredTrack> eligible = applyRecency(scored, history);
        if (eligible.isEmpty()) {
            lastSelectionRung = OptionalInt.empty();
            return Optional.empty();
        }
        eligible.sort(ranking());
        int limit = Math.min(topK, eligible.size());
        List<ScoredTrack> top = eligible.subList(0, limit);
        lastSelectionRung = OptionalInt.of(rung);
        return Optional.of(pickWeighted(top).track);
    }

    /**
     * True when {@link #select} would find an in-lane candidate. Does not draw
     * from {@link Random} and does not change {@link #lastSelectionRung()}.
     *
     * @param request    context, bucket, and priority
     * @param candidates playable library tracks
     * @param recency    in-memory play history
     * @return whether a match exists
     */
    public boolean hasEligibleMatch(
            TrackRequest request,
            List<LibraryTrack> candidates,
            RecencyHistory recency) {
        Objects.requireNonNull(request, "request");
        RecencyHistory history = recency == null ? new RecencyHistory() : recency;
        List<LibraryTrack> pool = inLane(request, playable(candidates));
        if (pool.isEmpty()) {
            return false;
        }
        int rung = bestRung(request, pool);
        if (rung == 0) {
            return false;
        }
        List<LibraryTrack> onRung = onRung(request, pool, rung);
        List<ScoredTrack> scored = scoreAll(request, onRung, rung);
        return !applyRecency(scored, history).isEmpty();
    }

    /**
     * Lane, rung, overlap, and tiebreaker score in {@code [0, 1]}.
     *
     * @param request selection request
     * @param track candidate track
     * @return match score before recency penalty, or 0 when ineligible
     */
    public double score(TrackRequest request, LibraryTrack track) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(track, "track");
        if (TrackLane.ofRequest(request) != TrackLane.ofCandidate(track.tags())) {
            return 0.0;
        }
        int rung = rungOf(request, track);
        if (rung == 0) {
            return 0.0;
        }
        return scoreOnRung(request, track, rung);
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
     * plays older than 20 keep a factor of 1. Ages {@code N+1}–20 decay toward
     * 1, dividing by {@code span} so age {@code N+1} takes the full 45% penalty.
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
        double penalty = MAX_RECENCY_PENALTY * (remaining / (double) span);
        double factor = 1.0 - penalty;
        return factor < 0.05 ? 0.05 : factor;
    }

    /**
     * Age-proportional multiplier used when the last-{@code N} window relaxes.
     *
     * The most recent play takes the full 45% penalty. Older plays inside
     * {@code N} keep a smaller penalty so they still outrank newer plays.
     * Never-played tracks keep {@code 1.0}.
     *
     * @param playsAgo 1 when the track was the most recent play, or 0 when absent
     * @return multiplier in {@code (0, 1]}
     */
    double relaxedRecencyFactor(int playsAgo) {
        if (playsAgo <= 0 || recencyN <= 0) {
            return 1.0;
        }
        if (playsAgo > recencyN) {
            return recencyFactor(playsAgo);
        }
        double penalty = MAX_RECENCY_PENALTY
                * ((recencyN - playsAgo + 1) / (double) recencyN);
        double factor = 1.0 - penalty;
        return factor < 0.05 ? 0.05 : factor;
    }

    /**
     * Draw weight after removing the rung base. Rung 2 tag overlap stays in
     * the weight. Recency is applied separately by the weighted pick.
     *
     * @param request selection request
     * @param track candidate track
     * @return {@code (score - rungBase) + 0.10}, or 0 when ineligible
     */
    double drawWeight(TrackRequest request, LibraryTrack track) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(track, "track");
        if (TrackLane.ofRequest(request) != TrackLane.ofCandidate(track.tags())) {
            return 0.0;
        }
        int rung = rungOf(request, track);
        if (rung == 0) {
            return 0.0;
        }
        return drawWeight(scoreOnRung(request, track, rung), rung);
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
                && isBlank(tags.structureId())
                && isBlank(tags.bossEntityId());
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

    /**
     * Best rung for {@code track} against {@code request}, or 0 when ineligible.
     *
     * @param request selection request
     * @param track candidate
     * @return 1-4, or 0
     */
    int rungOf(TrackRequest request, LibraryTrack track) {
        ContextFingerprint context = request.context();
        ContextFingerprint tags = track.tags();
        boolean environmentOk = sameEnvironment(context, tags);
        if (environmentOk && exactMatch(context, tags)) {
            return 1;
        }
        if (environmentOk && tagOverlapRatio(context, tags) > 0.0) {
            return 2;
        }
        if (environmentOk && categoryMatch(context, tags)) {
            return 3;
        }
        if (dimensionOrUntagged(context, tags) || genericCombatMatchesAnyDimension(request, tags)) {
            return 4;
        }
        return 0;
    }

    private List<ScoredTrack> scoreAll(TrackRequest request, List<LibraryTrack> pool, int rung) {
        List<ScoredTrack> scored = new ArrayList<>(pool.size());
        for (LibraryTrack track : pool) {
            double raw = scoreOnRung(request, track, rung);
            scored.add(new ScoredTrack(track, raw, raw, 1.0, rung));
        }
        return scored;
    }

    private double scoreOnRung(TrackRequest request, LibraryTrack track, int rung) {
        double base;
        if (rung == 1) {
            base = RUNG1_BASE;
        } else if (rung == 2) {
            base = RUNG2_BASE + RUNG2_OVERLAP * tagOverlapRatio(request.context(), track.tags());
        } else if (rung == 3) {
            base = RUNG3_BASE;
        } else {
            base = RUNG4_BASE;
        }
        double raw = base + tiebreakers(request, track);
        if (raw < 0.0) {
            return 0.0;
        }
        if (raw > 1.0) {
            return 1.0;
        }
        return raw;
    }

    private double tiebreakers(TrackRequest request, LibraryTrack track) {
        ContextFingerprint context = request.context();
        ContextFingerprint tags = track.tags();
        double bonus = 0.0;
        bonus += textBonus(tags.timeOfDay(), context.timeOfDay(), TIE_TIME);
        bonus += textBonus(tags.weather(), context.weather(), TIE_WEATHER);
        bonus += bucketBonus(request.lengthBucket(), track.bucket());
        bonus += textBonus(tags.activity(), context.activity(), TIE_ACTIVITY);
        bonus += flagBonus(tags.highAltitude(), context.highAltitude());
        bonus += flagBonus(tags.sheltered(), context.sheltered());
        bonus += flagBonus(tags.deepUnderground(), context.deepUnderground());
        bonus += flagBonus(tags.bossBarActive(), context.bossBarActive());
        bonus += flagBonus(tags.nearSettlement(), context.nearSettlement());
        bonus += flagBonus(tags.raidActive(), context.raidActive());
        bonus += flagBonus(tags.inDanger(), context.inDanger());
        bonus += moonBonus(tags.moonPhase(), context.moonPhase());
        bonus += textBonus(tags.biomePrecipitation(), context.biomePrecipitation(), TIE_FLAG);
        bonus += temperatureBonus(tags.biomeTemperature(), context.biomeTemperature());
        return bonus;
    }

    private List<ScoredTrack> applyRecency(List<ScoredTrack> scored, RecencyHistory history) {
        int window = recencyN;
        while (window >= 0) {
            List<ScoredTrack> kept = new ArrayList<>();
            for (ScoredTrack candidate : scored) {
                if (history.isWithinLast(candidate.track.id(), window)) {
                    continue;
                }
                kept.add(candidate);
            }
            if (!kept.isEmpty() || window == 0) {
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
            double factor = ago > 0 && ago <= recencyN
                    ? relaxedRecencyFactor(ago)
                    : recencyFactor(ago);
            penalized.add(new ScoredTrack(
                    candidate.track,
                    candidate.rawScore * factor,
                    candidate.rawScore,
                    factor,
                    candidate.rung));
        }
        return penalized;
    }

    private ScoredTrack pickWeighted(List<ScoredTrack> top) {
        double total = 0.0;
        for (ScoredTrack candidate : top) {
            total += weightedDraw(candidate);
        }
        if (total <= 0.0) {
            return top.get(random.nextInt(top.size()));
        }
        double draw = random.nextDouble() * total;
        double cursor = 0.0;
        for (ScoredTrack candidate : top) {
            cursor += weightedDraw(candidate);
            if (draw <= cursor) {
                return candidate;
            }
        }
        return top.get(top.size() - 1);
    }

    private static double weightedDraw(ScoredTrack candidate) {
        return drawWeight(candidate.rawScore, candidate.rung) * candidate.recencyFactor;
    }

    private static double drawWeight(double score, int rung) {
        return Math.max(0.0, (score - rungBase(rung)) + DRAW_WEIGHT_FLOOR);
    }

    private static double rungBase(int rung) {
        if (rung == 1) {
            return RUNG1_BASE;
        }
        if (rung == 2) {
            return RUNG2_BASE;
        }
        if (rung == 3) {
            return RUNG3_BASE;
        }
        return RUNG4_BASE;
    }

    private int bestRung(TrackRequest request, List<LibraryTrack> pool) {
        int best = 0;
        for (LibraryTrack track : pool) {
            int rung = rungOf(request, track);
            if (rung > 0 && (best == 0 || rung < best)) {
                best = rung;
            }
        }
        return best;
    }

    private List<LibraryTrack> onRung(TrackRequest request, List<LibraryTrack> pool, int rung) {
        List<LibraryTrack> matched = new ArrayList<>();
        for (LibraryTrack track : pool) {
            if (rungOf(request, track) == rung) {
                matched.add(track);
            }
        }
        return matched;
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

    private static List<LibraryTrack> inLane(TrackRequest request, List<LibraryTrack> pool) {
        TrackLane lane = TrackLane.ofRequest(request);
        List<LibraryTrack> matched = new ArrayList<>();
        for (LibraryTrack track : pool) {
            if (TrackLane.ofCandidate(track.tags()) == lane) {
                matched.add(track);
            }
        }
        return matched;
    }

    private static boolean exactMatch(ContextFingerprint context, ContextFingerprint tags) {
        if (tags == null || context == null) {
            return false;
        }
        if (sameText(tags.biomeId(), context.biomeId())) {
            return true;
        }
        if (sameText(tags.structureId(), context.structureId())) {
            return true;
        }
        if (sameText(tags.bossEntityId(), context.bossEntityId())) {
            return true;
        }
        return raidMatch(context, tags);
    }

    private static boolean raidMatch(ContextFingerprint context, ContextFingerprint tags) {
        return context.bossBarActive()
                && tags.bossBarActive()
                && isBlank(context.bossEntityId())
                && isBlank(tags.bossEntityId());
    }

    static double tagOverlapRatio(ContextFingerprint context, ContextFingerprint tags) {
        Set<String> left = meaningfulTags(context == null ? null : context.biomeTags());
        Set<String> right = meaningfulTags(tags == null ? null : tags.biomeTags());
        if (left.isEmpty() || right.isEmpty()) {
            return 0.0;
        }
        int shared = 0;
        for (String tag : left) {
            if (right.contains(tag)) {
                shared++;
            }
        }
        if (shared == 0) {
            return 0.0;
        }
        Set<String> union = new HashSet<>(left);
        union.addAll(right);
        return shared / (double) union.size();
    }

    private static Set<String> meaningfulTags(Set<String> tags) {
        Set<String> meaningful = new HashSet<>();
        if (tags == null) {
            return meaningful;
        }
        for (String tag : tags) {
            if (tag == null || tag.isBlank() || isBroadDimensionTag(tag)) {
                continue;
            }
            meaningful.add(AsciiText.lower(tag.trim()));
        }
        return meaningful;
    }

    static boolean isBroadDimensionTag(String tag) {
        String path = tagPath(tag);
        return "is_overworld".equals(path) || "is_nether".equals(path) || "is_end".equals(path);
    }

    private static boolean categoryMatch(ContextFingerprint context, ContextFingerprint tags) {
        BiomeCategory requested = BiomeCategories.of(context);
        BiomeCategory candidate = BiomeCategories.of(tags);
        return requested != BiomeCategory.UNKNOWN && requested == candidate;
    }

    private static boolean dimensionOrUntagged(ContextFingerprint context, ContextFingerprint tags) {
        if (isUntagged(tags)) {
            return true;
        }
        return sameDimension(tags == null ? null : tags.dimension(), context.dimension());
    }

    /**
     * Blank-dimension combat tracks, including filename-parser generics, match
     * any dimension. An explicit foreign dimension stays excluded.
     */
    private static boolean genericCombatMatchesAnyDimension(
            TrackRequest request, ContextFingerprint tags) {
        if (request == null || tags == null) {
            return false;
        }
        if (TrackLane.ofRequest(request) != TrackLane.COMBAT) {
            return false;
        }
        if (TrackLane.ofCandidate(tags) != TrackLane.COMBAT) {
            return false;
        }
        return isBlank(tags.dimension());
    }

    private static boolean sameEnvironment(ContextFingerprint context, ContextFingerprint tags) {
        return environmentOf(context).equals(environmentOf(tags));
    }

    static String environmentOf(ContextFingerprint fingerprint) {
        if (fingerprint == null) {
            return ContextFingerprint.ENVIRONMENT_SURFACE;
        }
        return ContextFingerprint.normalizeEnvironment(
                fingerprint.environment(), fingerprint.underground(), fingerprint.activity());
    }

    private static double textBonus(String tag, String requested, double weight) {
        if (isBlank(tag) || isBlank(requested)) {
            return 0.0;
        }
        return AsciiText.equalsIgnoreCase(tag, requested) ? weight : 0.0;
    }

    private static double bucketBonus(TrackLengthBucket requested, TrackLengthBucket actual) {
        if (requested == null || actual == null) {
            return 0.0;
        }
        return requested == actual ? TIE_BUCKET : 0.0;
    }

    private static double flagBonus(boolean tag, boolean requested) {
        return tag && requested ? TIE_FLAG : 0.0;
    }

    private static double temperatureBonus(Double tag, Double requested) {
        if (tag == null || requested == null) {
            return 0.0;
        }
        return Math.abs(tag - requested) <= TEMPERATURE_CLOSE ? TIE_TEMPERATURE : 0.0;
    }

    private static double moonBonus(Integer tag, Integer requested) {
        if (tag == null || requested == null) {
            return 0.0;
        }
        return tag.intValue() == requested.intValue() ? TIE_FLAG : 0.0;
    }

    private static boolean sameText(String left, String right) {
        return !isBlank(left) && !isBlank(right) && AsciiText.equalsIgnoreCase(left, right);
    }

    private static boolean sameDimension(String left, String right) {
        return !isBlank(left) && !isBlank(right)
                && AsciiText.equalsIgnoreCase(normalizeDimension(left), normalizeDimension(right));
    }

    private static String normalizeDimension(String dimension) {
        String path = tagPath(dimension);
        if ("the_nether".equals(path)) {
            return "nether";
        }
        if ("the_end".equals(path)) {
            return "end";
        }
        return path;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String tagPath(String tag) {
        if (tag == null) {
            return "";
        }
        String trimmed = tag.trim();
        int colon = trimmed.indexOf(':');
        String path = colon >= 0 ? trimmed.substring(colon + 1) : trimmed;
        if (path.startsWith("#")) {
            path = path.substring(1);
        }
        return AsciiText.lower(path);
    }

    private static Comparator<ScoredTrack> ranking() {
        return Comparator
                .comparingDouble((ScoredTrack scored) -> scored.score)
                .reversed()
                .thenComparing(scored -> scored.track.id());
    }

    private static final class ScoredTrack {
        private final LibraryTrack track;
        private final double score;
        private final double rawScore;
        private final double recencyFactor;
        private final int rung;

        private ScoredTrack(
                LibraryTrack track,
                double score,
                double rawScore,
                double recencyFactor,
                int rung) {
            this.track = track;
            this.score = score;
            this.rawScore = rawScore;
            this.recencyFactor = recencyFactor;
            this.rung = rung;
        }
    }
}
