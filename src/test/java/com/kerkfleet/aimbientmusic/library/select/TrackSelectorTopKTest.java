package com.kerkfleet.aimbientmusic.library.select;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Spec 2 DW-17: score-weighted top-K selection with a fixed seed.
 */
class TrackSelectorTopKTest {

    private static final long SEED = 17_017L;

    @Test
    @DisplayName("Default K is 6 and stays inside 5-8")
    void defaultTopKIsSixAndClamped() {
        assertEquals(6, new TrackSelector(new Random(SEED)).topK());
        assertEquals(5, new TrackSelector(new Random(SEED), 3, 5, 0.0).topK());
        assertEquals(8, new TrackSelector(new Random(SEED), 12, 5, 0.0).topK());
        assertEquals(5, TrackSelector.MIN_TOP_K);
        assertEquals(8, TrackSelector.MAX_TOP_K);
    }

    @Test
    @DisplayName("Lower-ranked candidates outside the top K are never picked")
    void lowerRankedCandidatesAreNeverPicked() {
        TrackSelector selector = new TrackSelector(new Random(SEED));
        List<LibraryTrack> library = rankedLibrary();
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        RecencyHistory recency = new RecencyHistory();
        Set<String> allowed = Set.of(
                "top-0", "top-1", "top-2", "top-3", "top-4", "top-5");

        for (int i = 0; i < 80; i++) {
            LibraryTrack picked = selector.select(request, library, recency).orElseThrow();
            assertTrue(allowed.contains(picked.id()), picked.id());
            assertFalse(picked.id().startsWith("low-"));
        }
    }

    @Test
    @DisplayName("Fewer than K candidates uses the whole pool")
    void fewerThanKUsesAllCandidates() {
        TrackSelector selector = new TrackSelector(new Random(SEED));
        List<LibraryTrack> library = List.of(
                SelectorFixtures.track("a", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM),
                SelectorFixtures.track("b", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM),
                SelectorFixtures.track("c", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM));
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        RecencyHistory recency = new RecencyHistory();
        Set<String> seen = new HashSet<>();

        for (int i = 0; i < 60; i++) {
            seen.add(selector.select(request, library, recency).orElseThrow().id());
        }

        assertEquals(Set.of("a", "b", "c"), seen);
    }

    @Test
    @DisplayName("The same seed produces the same top-K picks")
    void sameSeedProducesSamePicks() {
        List<LibraryTrack> library = rankedLibrary();
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);

        List<String> first = draw(new TrackSelector(new Random(SEED)), library, request, 20);
        List<String> second = draw(new TrackSelector(new Random(SEED)), library, request, 20);

        assertEquals(first, second);
    }

    @Test
    @DisplayName("Unequal scores inside the top K are drawn in proportion to score")
    void unequalTopKScoresAreWeightedNotUniform() {
        TrackSelector selector = new TrackSelector(new Random(SEED));
        List<LibraryTrack> library = unequalTopKLibrary();
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        RecencyHistory recency = new RecencyHistory();

        double highScore = selector.score(request, library.get(0));
        double lowScore = selector.score(request, library.get(library.size() - 1));
        assertTrue(highScore > lowScore);
        for (int i = 1; i < library.size(); i++) {
            assertTrue(selector.score(request, library.get(i - 1))
                    > selector.score(request, library.get(i)));
        }

        int draws = 600;
        int highCount = 0;
        int lowCount = 0;
        for (int i = 0; i < draws; i++) {
            String id = selector.select(request, library, recency).orElseThrow().id();
            if ("weight-high".equals(id)) {
                highCount++;
            } else if ("weight-low".equals(id)) {
                lowCount++;
            }
        }

        int uniformShare = draws / library.size();
        assertTrue(highCount > lowCount,
                "score-weighted picks must favor the higher score; high="
                        + highCount + " low=" + lowCount);
        assertTrue(highCount > uniformShare,
                "uniform top-K would land near " + uniformShare + "; high=" + highCount);
        assertTrue(lowCount < uniformShare,
                "uniform top-K would land near " + uniformShare + "; low=" + lowCount);
    }

    @Test
    @DisplayName("Over many draws more than one top candidate is chosen")
    void manyDrawsChooseMoreThanOneTopCandidate() {
        TrackSelector selector = new TrackSelector(new Random(SEED));
        List<LibraryTrack> library = rankedLibrary();
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        RecencyHistory recency = new RecencyHistory();
        Set<String> seen = new HashSet<>();

        for (int i = 0; i < 80; i++) {
            seen.add(selector.select(request, library, recency).orElseThrow().id());
        }

        assertTrue(seen.size() > 1, "expected weighted top-K to pick more than one track");
    }

    private static List<String> draw(
            TrackSelector selector,
            List<LibraryTrack> library,
            TrackRequest request,
            int count) {
        RecencyHistory recency = new RecencyHistory();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ids.add(selector.select(request, library, recency).orElseThrow().id());
        }
        return ids;
    }

    private static List<LibraryTrack> rankedLibrary() {
        List<LibraryTrack> tracks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tracks.add(SelectorFixtures.track(
                    "top-" + i, SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM));
        }
        for (int i = 0; i < 4; i++) {
            tracks.add(SelectorFixtures.track(
                    "low-" + i, SelectorFixtures.desertNight(), TrackLengthBucket.MEDIUM));
        }
        return tracks;
    }

    private static ContextFingerprint worseForestNightRainMining() {
        ContextFingerprint base = SelectorFixtures.forestNightRainMining();
        return new ContextFingerprint(
                base.dimension(),
                base.biomeId(),
                base.biomeTags(),
                base.underground(),
                base.timeOfDay(),
                base.weather(),
                base.activity(),
                base.inCombat(),
                base.nearBoss(),
                base.structureId(),
                base.bossEntityId(),
                base.environment(),
                base.biomeTemperature(),
                base.biomePrecipitation(),
                base.bossBarActive(),
                true,
                true,
                base.deepUnderground());
    }

    private static List<LibraryTrack> unequalTopKLibrary() {
        return List.of(
                SelectorFixtures.track(
                        "weight-high", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM),
                SelectorFixtures.track(
                        "weight-rain", SelectorFixtures.forestDayRain(), TrackLengthBucket.MEDIUM),
                SelectorFixtures.track(
                        "weight-night", SelectorFixtures.forestNightRain(), TrackLengthBucket.MEDIUM),
                SelectorFixtures.track(
                        "weight-mining",
                        SelectorFixtures.forestNightRainMining(),
                        TrackLengthBucket.MEDIUM),
                SelectorFixtures.track(
                        "weight-cave",
                        SelectorFixtures.forestNightRainMining(),
                        TrackLengthBucket.LONG),
                SelectorFixtures.track(
                        "weight-low",
                        worseForestNightRainMining(),
                        TrackLengthBucket.SHORT));
    }
}
