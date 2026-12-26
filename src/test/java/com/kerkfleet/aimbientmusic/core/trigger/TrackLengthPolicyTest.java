package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;

/**
 * Context-to-bucket mapping, weighted ambient draws, and Short/Dynamic/Long shifts.
 */
class TrackLengthPolicyTest {

    private static final long SEED = 20261226L;
    private static final int SAMPLES = 5_000;
    private static final double TOLERANCE = 0.04;

    private final TrackLengthPolicy policy = new TrackLengthPolicy(SeededRandom.of(1L));

    @Test
    @DisplayName("Critical health defaults to SHORT")
    void criticalHealthDefaultsToShort() {
        ContextSnapshot hurt = Snapshots.builder().health(4.0f).build();
        assertEquals(TrackLengthBucket.SHORT, policy.contextDefault(hurt, false, false, 0L));
        assertEquals(
                TrackLengthBucket.SHORT,
                policy.choose(hurt, false, false, 0L, TrackLengthPreference.LONG, 0.17));
    }

    @Test
    @DisplayName("Critical health uses real max health")
    void criticalHealthUsesRealMaxHealth() {
        assertEquals(
                TrackLengthBucket.SHORT,
                policy.contextDefault(
                        Snapshots.builder().maxHealth(20.0f).health(6.0f).build(),
                        false,
                        false,
                        0L));
        assertEquals(
                TrackLengthBucket.SHORT,
                policy.contextDefault(
                        Snapshots.builder().maxHealth(40.0f).health(12.0f).build(),
                        false,
                        false,
                        0L));
        assertEquals(
                TrackLengthBucket.MEDIUM,
                policy.contextDefault(
                        Snapshots.builder().maxHealth(40.0f).health(13.0f).build(),
                        false,
                        false,
                        0L));
        assertEquals(
                TrackLengthBucket.MEDIUM,
                policy.contextDefault(
                        Snapshots.builder().maxHealth(20.0f).health(7.0f).build(),
                        false,
                        false,
                        0L));
    }

    @Test
    @DisplayName("Short and Long shift one bucket and clamp at SHORT and EXTENDED")
    void preferenceShiftsAndClamps() {
        assertEquals(
                TrackLengthBucket.SHORT,
                policy.applyPreference(TrackLengthBucket.MEDIUM, TrackLengthPreference.SHORT));
        assertEquals(
                TrackLengthBucket.SHORT,
                policy.applyPreference(TrackLengthBucket.SHORT, TrackLengthPreference.SHORT));
        assertEquals(
                TrackLengthBucket.LONG,
                policy.applyPreference(TrackLengthBucket.MEDIUM, TrackLengthPreference.LONG));
        assertEquals(
                TrackLengthBucket.EXTENDED,
                policy.applyPreference(TrackLengthBucket.LONG, TrackLengthPreference.LONG));
        assertEquals(
                TrackLengthBucket.EXTENDED,
                policy.applyPreference(TrackLengthBucket.EXTENDED, TrackLengthPreference.LONG));
        assertEquals(
                TrackLengthBucket.LONG,
                policy.applyPreference(TrackLengthBucket.EXTENDED, TrackLengthPreference.SHORT));
        assertEquals(
                TrackLengthBucket.MEDIUM,
                policy.applyPreference(TrackLengthBucket.MEDIUM, TrackLengthPreference.DYNAMIC));
    }

    @Test
    @DisplayName("Dynamic ambient draws all four buckets near the locked shares")
    void dynamicAmbientSharesMatchLockedWeights() {
        Map<TrackLengthBucket, Integer> counts = drawAmbient(TrackLengthPreference.DYNAMIC, SEED);
        assertAllBucketsPresent(counts);
        assertShare(counts, TrackLengthBucket.SHORT, 0.15);
        assertShare(counts, TrackLengthBucket.MEDIUM, 0.20);
        assertShare(counts, TrackLengthBucket.LONG, 0.35);
        assertShare(counts, TrackLengthBucket.EXTENDED, 0.30);
        int longOrExtended = counts.get(TrackLengthBucket.LONG) + counts.get(TrackLengthBucket.EXTENDED);
        assertTrue(longOrExtended > SAMPLES / 2, "LONG+EXTENDED should be the majority");
    }

    @Test
    @DisplayName("COMBAT picks only SHORT or MEDIUM and BOSS picks only MEDIUM or LONG")
    void combatAndBossStayInsideLaneSets() {
        TrackLengthPolicy seeded = new TrackLengthPolicy(SeededRandom.of(SEED));
        ContextSnapshot exploring = Snapshots.plains();
        boolean combatShort = false;
        boolean combatMedium = false;
        boolean bossMedium = false;
        boolean bossLong = false;
        for (int i = 0; i < SAMPLES; i++) {
            TrackLengthBucket combat = seeded.choose(
                    exploring, true, false, 0L, TrackLengthPreference.DYNAMIC, 0.99);
            assertTrue(
                    combat == TrackLengthBucket.SHORT || combat == TrackLengthBucket.MEDIUM,
                    "combat bucket " + combat);
            combatShort |= combat == TrackLengthBucket.SHORT;
            combatMedium |= combat == TrackLengthBucket.MEDIUM;
            TrackLengthBucket boss = seeded.choose(
                    exploring, false, true, 0L, TrackLengthPreference.DYNAMIC, 0.99);
            assertTrue(
                    boss == TrackLengthBucket.MEDIUM || boss == TrackLengthBucket.LONG,
                    "boss bucket " + boss);
            bossMedium |= boss == TrackLengthBucket.MEDIUM;
            bossLong |= boss == TrackLengthBucket.LONG;
        }
        assertTrue(combatShort && combatMedium);
        assertTrue(bossMedium && bossLong);
    }

    @Test
    @DisplayName("COMBAT and BOSS preference shifts stay inside the lane set")
    void combatAndBossPreferenceStayInsideLane() {
        TrackLengthPolicy seeded = new TrackLengthPolicy(SeededRandom.of(SEED));
        ContextSnapshot exploring = Snapshots.plains();
        for (TrackLengthPreference preference : TrackLengthPreference.values()) {
            for (int i = 0; i < 500; i++) {
                TrackLengthBucket combat = seeded.choose(
                        exploring, true, false, 0L, preference, 0.0);
                assertTrue(combat == TrackLengthBucket.SHORT || combat == TrackLengthBucket.MEDIUM);
                TrackLengthBucket boss = seeded.choose(
                        exploring, false, true, 0L, preference, 0.0);
                assertTrue(boss == TrackLengthBucket.MEDIUM || boss == TrackLengthBucket.LONG);
            }
        }
    }

    @Test
    @DisplayName("Short preference raises ambient SHORT+MEDIUM; Long raises LONG+EXTENDED")
    void preferenceShiftsAmbientShares() {
        Map<TrackLengthBucket, Integer> dynamic = drawAmbient(TrackLengthPreference.DYNAMIC, SEED);
        Map<TrackLengthBucket, Integer> preferShort = drawAmbient(TrackLengthPreference.SHORT, SEED + 1);
        Map<TrackLengthBucket, Integer> preferLong = drawAmbient(TrackLengthPreference.LONG, SEED + 2);
        assertAllBucketsPresent(preferShort);
        assertAllBucketsPresent(preferLong);
        int dynamicShortMedium = dynamic.get(TrackLengthBucket.SHORT) + dynamic.get(TrackLengthBucket.MEDIUM);
        int shortPrefShortMedium =
                preferShort.get(TrackLengthBucket.SHORT) + preferShort.get(TrackLengthBucket.MEDIUM);
        int dynamicLongExtended = dynamic.get(TrackLengthBucket.LONG) + dynamic.get(TrackLengthBucket.EXTENDED);
        int longPrefLongExtended =
                preferLong.get(TrackLengthBucket.LONG) + preferLong.get(TrackLengthBucket.EXTENDED);
        assertTrue(shortPrefShortMedium > dynamicShortMedium);
        assertTrue(longPrefLongExtended > dynamicLongExtended);
        assertShare(preferShort, TrackLengthBucket.SHORT, 0.30);
        assertShare(preferShort, TrackLengthBucket.MEDIUM, 0.35);
        assertShare(preferShort, TrackLengthBucket.LONG, 0.25);
        assertShare(preferShort, TrackLengthBucket.EXTENDED, 0.10);
        assertShare(preferLong, TrackLengthBucket.SHORT, 0.05);
        assertShare(preferLong, TrackLengthBucket.MEDIUM, 0.10);
        assertShare(preferLong, TrackLengthBucket.LONG, 0.40);
        assertShare(preferLong, TrackLengthBucket.EXTENDED, 0.45);
    }

    @Test
    @DisplayName("Same seed draws the same ambient sequence")
    void sameSeedSameAmbientSequence() {
        assertEquals(ambientSequence(SEED), ambientSequence(SEED));
    }

    private static Map<TrackLengthBucket, Integer> drawAmbient(TrackLengthPreference preference, long seed) {
        TrackLengthPolicy seeded = new TrackLengthPolicy(SeededRandom.of(seed));
        Map<TrackLengthBucket, Integer> counts = emptyCounts();
        ContextSnapshot exploring = Snapshots.plains();
        for (int i = 0; i < SAMPLES; i++) {
            TrackLengthBucket bucket = seeded.choose(exploring, false, false, 0L, preference, 0.17);
            counts.put(bucket, counts.get(bucket) + 1);
        }
        return counts;
    }

    private static String ambientSequence(long seed) {
        TrackLengthPolicy seeded = new TrackLengthPolicy(SeededRandom.of(seed));
        StringBuilder builder = new StringBuilder();
        ContextSnapshot exploring = Snapshots.plains();
        for (int i = 0; i < 20; i++) {
            builder.append(seeded.choose(
                    exploring, false, false, 0L, TrackLengthPreference.DYNAMIC, 0.17).name());
        }
        return builder.toString();
    }

    private static Map<TrackLengthBucket, Integer> emptyCounts() {
        Map<TrackLengthBucket, Integer> counts = new EnumMap<>(TrackLengthBucket.class);
        for (TrackLengthBucket bucket : TrackLengthBucket.values()) {
            counts.put(bucket, 0);
        }
        return counts;
    }

    private static void assertAllBucketsPresent(Map<TrackLengthBucket, Integer> counts) {
        for (TrackLengthBucket bucket : TrackLengthBucket.values()) {
            assertTrue(counts.get(bucket) > 0, bucket + " never appeared");
        }
    }

    private static void assertShare(
            Map<TrackLengthBucket, Integer> counts, TrackLengthBucket bucket, double expected) {
        double share = counts.get(bucket) / (double) SAMPLES;
        assertTrue(
                Math.abs(share - expected) <= TOLERANCE,
                bucket + " share " + share + " expected " + expected);
    }
}
