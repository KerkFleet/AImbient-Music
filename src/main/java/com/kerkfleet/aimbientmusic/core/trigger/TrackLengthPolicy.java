package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.Objects;
import java.util.Random;

import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;

/**
 * Chooses a {@link TrackLengthBucket} from context, player preference, and
 * occasional ambient vignettes.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class TrackLengthPolicy {

    static final float MAX_HEALTH = 20.0f;
    static final float CRITICAL_HEALTH_FRACTION = 0.30f;
    static final long SETTLED_IDLE_MILLIS = 120_000L;

    private final Random random;

    /**
     * Creates a policy that draws vignettes from {@code random}.
     *
     * @param random injected source; must not be null
     */
    public TrackLengthPolicy(Random random) {
        this.random = Objects.requireNonNull(random, "random cannot be null");
    }

    /**
     * Maps settled context to the default bucket before preference or vignette.
     *
     * @param snapshot          settled snapshot
     * @param inCombat          gated combat
     * @param nearBoss          debounced boss
     * @param settledIdleMillis unpaused time since the last settled change
     * @return context default bucket
     */
    public TrackLengthBucket contextDefault(
            ContextSnapshot snapshot, boolean inCombat, boolean nearBoss, long settledIdleMillis) {
        Objects.requireNonNull(snapshot, "snapshot cannot be null");
        if (inCombat || nearBoss || isCriticalHealth(snapshot) || isTransientActivity(snapshot)) {
            return TrackLengthBucket.SHORT;
        }
        if (settledIdleMillis >= SETTLED_IDLE_MILLIS && isIdleActivity(snapshot)) {
            return TrackLengthBucket.LONG;
        }
        return TrackLengthBucket.MEDIUM;
    }

    /**
     * Applies Short / Dynamic / Long, clamping at the ends.
     *
     * @param bucket     context default
     * @param preference player setting
     * @return shifted bucket
     */
    public TrackLengthBucket applyPreference(TrackLengthBucket bucket, TrackLengthPreference preference) {
        Objects.requireNonNull(bucket, "bucket cannot be null");
        Objects.requireNonNull(preference, "preference cannot be null");
        return switch (preference) {
            case SHORT -> stepDown(bucket);
            case DYNAMIC -> bucket;
            case LONG -> stepUp(bucket);
        };
    }

    /**
     * Occasionally steps an ambient Medium/Long pick down one bucket.
     *
     * Combat, boss, and {@link TrackLengthBucket#SHORT} never step down.
     *
     * @param bucket        bucket after preference
     * @param combatOrBoss  true when the pick is for combat or boss
     * @param vignetteChance chance in {@code [0, 1]}
     * @return possibly shortened bucket
     */
    public TrackLengthBucket applyVignette(
            TrackLengthBucket bucket, boolean combatOrBoss, double vignetteChance) {
        Objects.requireNonNull(bucket, "bucket cannot be null");
        if (combatOrBoss || bucket == TrackLengthBucket.SHORT) {
            return bucket;
        }
        if (random.nextDouble() < vignetteChance) {
            return stepDown(bucket);
        }
        return bucket;
    }

    /**
     * Full pick: context default, preference shift, then vignette.
     *
     * @param snapshot          settled snapshot
     * @param inCombat          gated combat
     * @param nearBoss          debounced boss
     * @param settledIdleMillis unpaused idle time
     * @param preference        player Track Length
     * @param vignetteChance    vignette chance
     * @return final bucket
     */
    public TrackLengthBucket choose(
            ContextSnapshot snapshot,
            boolean inCombat,
            boolean nearBoss,
            long settledIdleMillis,
            TrackLengthPreference preference,
            double vignetteChance) {
        TrackLengthBucket bucket = contextDefault(snapshot, inCombat, nearBoss, settledIdleMillis);
        bucket = applyPreference(bucket, preference);
        return applyVignette(bucket, inCombat || nearBoss, vignetteChance);
    }

    static boolean isCriticalHealth(ContextSnapshot snapshot) {
        return snapshot.health() > 0.0f && snapshot.health() <= MAX_HEALTH * CRITICAL_HEALTH_FRACTION;
    }

    static TrackLengthBucket stepDown(TrackLengthBucket bucket) {
        return switch (bucket) {
            case LONG -> TrackLengthBucket.MEDIUM;
            case MEDIUM, SHORT -> TrackLengthBucket.SHORT;
        };
    }

    static TrackLengthBucket stepUp(TrackLengthBucket bucket) {
        return switch (bucket) {
            case SHORT -> TrackLengthBucket.MEDIUM;
            case MEDIUM, LONG -> TrackLengthBucket.LONG;
        };
    }

    private static boolean isTransientActivity(ContextSnapshot snapshot) {
        String activity = snapshot.activity();
        return "combat".equals(activity) || "dying".equals(activity);
    }

    private static boolean isIdleActivity(ContextSnapshot snapshot) {
        String activity = snapshot.activity();
        return "idle".equals(activity) || "standing".equals(activity);
    }
}
