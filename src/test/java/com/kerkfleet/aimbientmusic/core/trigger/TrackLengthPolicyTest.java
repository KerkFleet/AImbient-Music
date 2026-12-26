package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;

/**
 * Context-to-bucket mapping and Short/Dynamic/Long shifts.
 */
class TrackLengthPolicyTest {

    private final TrackLengthPolicy policy = new TrackLengthPolicy(SeededRandom.of(1L));

    @Test
    @DisplayName("Combat, boss, and critical health default to SHORT")
    void transientContextsDefaultToShort() {
        ContextSnapshot exploring = Snapshots.plains();
        assertEquals(TrackLengthBucket.SHORT, policy.contextDefault(exploring, true, false, 0L));
        assertEquals(TrackLengthBucket.SHORT, policy.contextDefault(exploring, false, true, 0L));
        ContextSnapshot hurt = Snapshots.builder().health(4.0f).build();
        assertEquals(TrackLengthBucket.SHORT, policy.contextDefault(hurt, false, false, 0L));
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
    @DisplayName("Exploration defaults to MEDIUM and settled idle defaults to LONG")
    void explorationAndIdleBuckets() {
        assertEquals(
                TrackLengthBucket.MEDIUM,
                policy.contextDefault(Snapshots.plains(), false, false, 0L));
        ContextSnapshot idle = Snapshots.builder().activity("idle").build();
        assertEquals(
                TrackLengthBucket.LONG,
                policy.contextDefault(idle, false, false, 120_000L));
    }

    @Test
    @DisplayName("Short and Long shift one bucket and clamp at the ends")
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
                TrackLengthBucket.LONG,
                policy.applyPreference(TrackLengthBucket.LONG, TrackLengthPreference.LONG));
        assertEquals(
                TrackLengthBucket.MEDIUM,
                policy.applyPreference(TrackLengthBucket.MEDIUM, TrackLengthPreference.DYNAMIC));
    }
}
