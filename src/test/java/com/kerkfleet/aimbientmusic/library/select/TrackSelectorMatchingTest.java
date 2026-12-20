package com.kerkfleet.aimbientmusic.library.select;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Spec 2 DW-11: weighted matching prefers context, bucket, and combat/boss tags.
 */
class TrackSelectorMatchingTest {

    private final TrackSelector selector = new TrackSelector(new Random(14L));

    @Test
    @DisplayName("Matching context scores higher than a mismatched tagged track")
    void matchingContextScoresHigherThanMismatch() {
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack match = SelectorFixtures.track(
                "forest", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack mismatch = SelectorFixtures.track(
                "desert", SelectorFixtures.desertNight(), TrackLengthBucket.MEDIUM);

        assertTrue(selector.score(request, match) > selector.score(request, mismatch));
    }

    @Test
    @DisplayName("Matching length bucket scores higher than a bucket mismatch")
    void matchingBucketScoresHigherThanMismatch() {
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack medium = SelectorFixtures.track(
                "medium", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack longer = SelectorFixtures.track(
                "long", SelectorFixtures.forestDay(), TrackLengthBucket.LONG);

        assertTrue(selector.score(request, medium) > selector.score(request, longer));
    }

    @Test
    @DisplayName("When any track fits the bucket, mismatched buckets are not selected")
    void bucketMismatchIsExcludedWhenAnotherTrackFits() {
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack medium = SelectorFixtures.track(
                "medium", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack longer = SelectorFixtures.track(
                "long", SelectorFixtures.forestDay(), TrackLengthBucket.LONG);
        RecencyHistory recency = new RecencyHistory();

        for (int i = 0; i < 40; i++) {
            LibraryTrack picked = selector.select(request, List.of(medium, longer), recency)
                    .orElseThrow();
            assertEquals("medium", picked.id());
        }
    }

    @Test
    @DisplayName("When no track fits the bucket, mismatches stay selectable")
    void bucketMismatchStaysWhenNothingFits() {
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.SHORT);
        LibraryTrack medium = SelectorFixtures.track(
                "medium", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        RecencyHistory recency = new RecencyHistory();

        LibraryTrack picked = selector.select(request, List.of(medium), recency).orElseThrow();
        assertEquals("medium", picked.id());
    }

    @Test
    @DisplayName("Combat requests prefer combat-tagged tracks")
    void combatRequestPrefersCombatTrack() {
        TrackRequest request = SelectorFixtures.combatRequest();
        LibraryTrack combat = SelectorFixtures.track(
                "combat", SelectorFixtures.combat(), TrackLengthBucket.MEDIUM);
        LibraryTrack ambient = SelectorFixtures.track(
                "ambient", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);

        assertTrue(selector.score(request, combat) > selector.score(request, ambient));
    }

    @Test
    @DisplayName("Boss requests prefer boss-tagged tracks")
    void bossRequestPrefersBossTrack() {
        TrackRequest request = SelectorFixtures.bossRequest();
        LibraryTrack boss = SelectorFixtures.track(
                "boss", SelectorFixtures.boss(), TrackLengthBucket.MEDIUM);
        LibraryTrack ambient = SelectorFixtures.track(
                "ambient", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);

        assertTrue(selector.score(request, boss) > selector.score(request, ambient));
    }

    @Test
    @DisplayName("Untagged tracks match as general ambient")
    void untaggedTracksMatchAsGeneralAmbient() {
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack untagged = SelectorFixtures.track(
                "drop-in", SelectorFixtures.untagged(), TrackLengthBucket.MEDIUM);
        LibraryTrack match = SelectorFixtures.track(
                "forest", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack mismatch = SelectorFixtures.track(
                "nether", SelectorFixtures.netherMismatch(), TrackLengthBucket.MEDIUM);

        assertTrue(TrackSelector.isUntagged(untagged.tags()));
        assertTrue(selector.score(request, untagged) > 0.0);
        assertTrue(selector.score(request, match) > selector.score(request, untagged));
        assertTrue(selector.score(request, untagged) > selector.score(request, mismatch));
        LibraryTrack picked = selector.select(request, List.of(untagged), new RecencyHistory())
                .orElseThrow();
        assertEquals("drop-in", picked.id());
    }

    @Test
    @DisplayName("Underground requests score cave tracks above surface tracks")
    void undergroundPrefersCaveTracks() {
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.cave(), TrackLengthBucket.MEDIUM);
        LibraryTrack cave = SelectorFixtures.track(
                "cave", SelectorFixtures.cave(), TrackLengthBucket.MEDIUM);
        LibraryTrack surface = SelectorFixtures.track(
                "surface", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);

        assertTrue(selector.score(request, cave) > selector.score(request, surface));
    }
}
