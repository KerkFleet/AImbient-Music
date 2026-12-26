package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.Objects;
import java.util.Random;

import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;

/**
 * Chooses a {@link TrackLengthBucket} from context, lane, and player preference.
 *
 * Ambient picks use a weighted draw. Combat and boss draws stay inside their
 * lane sets. Critical health still forces {@link TrackLengthBucket#SHORT}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class TrackLengthPolicy {

    static final float CRITICAL_HEALTH_FRACTION = 0.30f;

    static final int DYNAMIC_SHORT = 15;
    static final int DYNAMIC_MEDIUM = 20;
    static final int DYNAMIC_LONG = 35;
    static final int DYNAMIC_EXTENDED = 30;

    static final int PREFER_SHORT_SHORT = 30;
    static final int PREFER_SHORT_MEDIUM = 35;
    static final int PREFER_SHORT_LONG = 25;
    static final int PREFER_SHORT_EXTENDED = 10;

    static final int PREFER_LONG_SHORT = 5;
    static final int PREFER_LONG_MEDIUM = 10;
    static final int PREFER_LONG_LONG = 40;
    static final int PREFER_LONG_EXTENDED = 45;

    private final Random random;

    /**
     * Creates a policy that draws buckets from {@code random}.
     *
     * @param random injected source; must not be null
     */
    public TrackLengthPolicy(Random random) {
        this.random = Objects.requireNonNull(random, "random cannot be null");
    }

    /**
     * Maps settled context to a default bucket before a full {@link #choose}.
     *
     * Critical health still forces {@link TrackLengthBucket#SHORT}. Other
     * ambient defaults are no longer a single bucket; callers that need the
     * weighted mix should use {@link #choose}.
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
        if (isCriticalHealth(snapshot)) {
            return TrackLengthBucket.SHORT;
        }
        if (nearBoss) {
            return TrackLengthBucket.MEDIUM;
        }
        if (inCombat) {
            return TrackLengthBucket.SHORT;
        }
        return TrackLengthBucket.MEDIUM;
    }

    /**
     * Applies Short / Dynamic / Long, clamping at {@link TrackLengthBucket#SHORT}
     * and {@link TrackLengthBucket#EXTENDED}.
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
     * Full pick: critical health, lane draw, then preference.
     *
     * Ambient preference shifts the weighted mix. Combat and boss draw from
     * their lane set, then apply a one-step Short/Long shift and clamp back
     * into that lane. {@code vignetteChance} is ignored.
     *
     * @param snapshot          settled snapshot
     * @param inCombat          gated combat
     * @param nearBoss          debounced boss
     * @param settledIdleMillis unpaused idle time
     * @param preference        player Track Length
     * @param vignetteChance    unused; kept so callers stay unchanged
     * @return final bucket
     */
    public TrackLengthBucket choose(
            ContextSnapshot snapshot,
            boolean inCombat,
            boolean nearBoss,
            long settledIdleMillis,
            TrackLengthPreference preference,
            double vignetteChance) {
        Objects.requireNonNull(snapshot, "snapshot cannot be null");
        Objects.requireNonNull(preference, "preference cannot be null");
        if (isCriticalHealth(snapshot)) {
            return TrackLengthBucket.SHORT;
        }
        if (nearBoss) {
            return clampToLane(
                    applyPreference(drawBoss(), preference),
                    TrackLengthBucket.MEDIUM,
                    TrackLengthBucket.LONG);
        }
        if (inCombat) {
            return clampToLane(
                    applyPreference(drawCombat(), preference),
                    TrackLengthBucket.SHORT,
                    TrackLengthBucket.MEDIUM);
        }
        return drawAmbient(preference);
    }

    static boolean isCriticalHealth(ContextSnapshot snapshot) {
        float maxHealth = snapshot.maxHealth();
        return snapshot.health() > 0.0f
                && maxHealth > 0.0f
                && snapshot.health() <= maxHealth * CRITICAL_HEALTH_FRACTION;
    }

    static TrackLengthBucket stepDown(TrackLengthBucket bucket) {
        return switch (bucket) {
            case EXTENDED -> TrackLengthBucket.LONG;
            case LONG -> TrackLengthBucket.MEDIUM;
            case MEDIUM, SHORT -> TrackLengthBucket.SHORT;
        };
    }

    static TrackLengthBucket stepUp(TrackLengthBucket bucket) {
        return switch (bucket) {
            case SHORT -> TrackLengthBucket.MEDIUM;
            case MEDIUM -> TrackLengthBucket.LONG;
            case LONG, EXTENDED -> TrackLengthBucket.EXTENDED;
        };
    }

    private TrackLengthBucket drawAmbient(TrackLengthPreference preference) {
        return switch (preference) {
            case SHORT -> drawWeighted(
                    PREFER_SHORT_SHORT,
                    PREFER_SHORT_MEDIUM,
                    PREFER_SHORT_LONG,
                    PREFER_SHORT_EXTENDED);
            case LONG -> drawWeighted(
                    PREFER_LONG_SHORT,
                    PREFER_LONG_MEDIUM,
                    PREFER_LONG_LONG,
                    PREFER_LONG_EXTENDED);
            case DYNAMIC -> drawWeighted(
                    DYNAMIC_SHORT, DYNAMIC_MEDIUM, DYNAMIC_LONG, DYNAMIC_EXTENDED);
        };
    }

    private TrackLengthBucket drawCombat() {
        return random.nextBoolean() ? TrackLengthBucket.SHORT : TrackLengthBucket.MEDIUM;
    }

    private TrackLengthBucket drawBoss() {
        return random.nextBoolean() ? TrackLengthBucket.MEDIUM : TrackLengthBucket.LONG;
    }

    private TrackLengthBucket drawWeighted(int shortWeight, int mediumWeight, int longWeight, int extendedWeight) {
        int roll = random.nextInt(shortWeight + mediumWeight + longWeight + extendedWeight);
        if (roll < shortWeight) {
            return TrackLengthBucket.SHORT;
        }
        roll -= shortWeight;
        if (roll < mediumWeight) {
            return TrackLengthBucket.MEDIUM;
        }
        roll -= mediumWeight;
        if (roll < longWeight) {
            return TrackLengthBucket.LONG;
        }
        return TrackLengthBucket.EXTENDED;
    }

    private static TrackLengthBucket clampToLane(
            TrackLengthBucket bucket, TrackLengthBucket low, TrackLengthBucket high) {
        if (bucket.ordinal() < low.ordinal()) {
            return low;
        }
        if (bucket.ordinal() > high.ordinal()) {
            return high;
        }
        return bucket;
    }
}
