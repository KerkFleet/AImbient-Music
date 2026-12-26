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
                withTemperature(SelectorFixtures.forestDay(), 0.7), TrackLengthBucket.MEDIUM);
        RecencyHistory recency = new RecencyHistory();

        double highScore = selector.score(request, library.get(0));
        double lowScore = selector.score(request, library.get(library.size() - 1));
        assertTrue(highScore > lowScore);
        for (int i = 1; i < library.size(); i++) {
            assertTrue(selector.score(request, library.get(i - 1))
                    > selector.score(request, library.get(i)),
                    library.get(i - 1).id() + " must outscore " + library.get(i).id());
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
    @DisplayName("Draw weights are 0.20 vs 0.10 on every rung with no recency")
    void drawWeightsAreTwoToOneOnEveryRung() {
        TrackSelector selector = new TrackSelector(new Random(SEED));
        assertRungDrawWeights(selector, 1, rungOneMatched(), rungOneUnmatched());
        assertRungDrawWeights(selector, 2, rungTwoMatched(), rungTwoUnmatched());
        assertRungDrawWeights(selector, 3, rungThreeMatched(), rungThreeUnmatched());
        assertRungDrawWeights(selector, 4, rungFourMatched(), rungFourUnmatched());
    }

    @Test
    @DisplayName("On rung 2, higher tag overlap gets a higher draw weight")
    void rungTwoHigherOverlapGetsHigherDrawWeight() {
        TrackSelector selector = new TrackSelector(new Random(SEED));
        TrackRequest request = forestOverlapRequest();
        LibraryTrack high = SelectorFixtures.track(
                "overlap-high",
                overlapTags("minecraft:birch_forest", Set.of(
                        "minecraft:is_forest", "minecraft:is_taiga", "forge:is_coniferous")),
                TrackLengthBucket.MEDIUM);
        LibraryTrack low = SelectorFixtures.track(
                "overlap-low",
                overlapTags("minecraft:dark_forest", Set.of("minecraft:is_forest")),
                TrackLengthBucket.MEDIUM);

        assertEquals(2, selector.rungOf(request, high));
        assertEquals(2, selector.rungOf(request, low));
        assertTrue(TrackSelector.tagOverlapRatio(request.context(), high.tags())
                > TrackSelector.tagOverlapRatio(request.context(), low.tags()));
        assertTrue(selector.drawWeight(request, high) > selector.drawWeight(request, low),
                "higher overlap must keep a higher draw weight when tiebreakers match");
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

    private static void assertRungDrawWeights(
            TrackSelector selector,
            int rung,
            LibraryTrack matched,
            LibraryTrack unmatched) {
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        assertEquals(rung, selector.rungOf(request, matched));
        assertEquals(rung, selector.rungOf(request, unmatched));
        double matchedWeight = selector.drawWeight(request, matched);
        double unmatchedWeight = selector.drawWeight(request, unmatched);
        double overlapBonus = 0.0;
        if (rung == 2) {
            overlapBonus = 0.06 * TrackSelector.tagOverlapRatio(
                    request.context(), matched.tags());
            assertEquals(
                    overlapBonus,
                    0.06 * TrackSelector.tagOverlapRatio(
                            request.context(), unmatched.tags()),
                    1.0e-12);
        }
        assertEquals(0.20 + overlapBonus, matchedWeight, 1.0e-12);
        assertEquals(0.10 + overlapBonus, unmatchedWeight, 1.0e-12);
        assertEquals(
                2.0,
                (matchedWeight - overlapBonus) / (unmatchedWeight - overlapBonus),
                1.0e-12);
    }

    private static TrackRequest forestOverlapRequest() {
        return SelectorFixtures.ambient(
                overlapTags("minecraft:forest", Set.of(
                        "minecraft:is_forest", "minecraft:is_taiga", "forge:is_coniferous")),
                TrackLengthBucket.MEDIUM);
    }

    private static LibraryTrack rungOneMatched() {
        return SelectorFixtures.track(
                "rung1-matched", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
    }

    private static LibraryTrack rungOneUnmatched() {
        return SelectorFixtures.track(
                "rung1-unmatched",
                withTimeWeatherActivity(SelectorFixtures.forestDay(), "night", "rain", "mining"),
                TrackLengthBucket.LONG);
    }

    private static LibraryTrack rungTwoMatched() {
        return SelectorFixtures.track(
                "rung2-matched",
                overlapTags("minecraft:birch_forest", Set.of("forest")),
                TrackLengthBucket.MEDIUM);
    }

    private static LibraryTrack rungTwoUnmatched() {
        return SelectorFixtures.track(
                "rung2-unmatched",
                withTimeWeatherActivity(
                        overlapTags("minecraft:birch_forest", Set.of("forest")),
                        "night",
                        "rain",
                        "mining"),
                TrackLengthBucket.LONG);
    }

    private static LibraryTrack rungThreeMatched() {
        return SelectorFixtures.track(
                "rung3-matched",
                overlapTags("minecraft:flower_forest", Set.of("woodland")),
                TrackLengthBucket.MEDIUM);
    }

    private static LibraryTrack rungThreeUnmatched() {
        return SelectorFixtures.track(
                "rung3-unmatched",
                withTimeWeatherActivity(
                        overlapTags("minecraft:flower_forest", Set.of("woodland")),
                        "night",
                        "rain",
                        "mining"),
                TrackLengthBucket.LONG);
    }

    private static LibraryTrack rungFourMatched() {
        return SelectorFixtures.track(
                "rung4-matched",
                overlapTags("minecraft:plains", Set.of("minecraft:is_plains")),
                TrackLengthBucket.MEDIUM);
    }

    private static LibraryTrack rungFourUnmatched() {
        return SelectorFixtures.track(
                "rung4-unmatched",
                withTimeWeatherActivity(
                        overlapTags("minecraft:plains", Set.of("minecraft:is_plains")),
                        "night",
                        "rain",
                        "mining"),
                TrackLengthBucket.LONG);
    }

    private static ContextFingerprint overlapTags(String biomeId, Set<String> tags) {
        ContextFingerprint forest = SelectorFixtures.forestDay();
        return new ContextFingerprint(
                forest.dimension(),
                biomeId,
                tags,
                forest.underground(),
                forest.timeOfDay(),
                forest.weather(),
                forest.activity(),
                forest.inCombat(),
                forest.nearBoss(),
                forest.structureId(),
                forest.bossEntityId(),
                forest.environment(),
                forest.biomeTemperature(),
                forest.biomePrecipitation(),
                forest.bossBarActive(),
                forest.highAltitude(),
                forest.sheltered(),
                forest.deepUnderground());
    }

    private static ContextFingerprint withTimeWeatherActivity(
            ContextFingerprint base, String timeOfDay, String weather, String activity) {
        return new ContextFingerprint(
                base.dimension(),
                base.biomeId(),
                base.biomeTags(),
                base.underground(),
                timeOfDay,
                weather,
                activity,
                base.inCombat(),
                base.nearBoss(),
                base.structureId(),
                base.bossEntityId(),
                base.environment(),
                base.biomeTemperature(),
                base.biomePrecipitation(),
                base.bossBarActive(),
                base.highAltitude(),
                base.sheltered(),
                base.deepUnderground());
    }

    private static ContextFingerprint withTemperature(ContextFingerprint base, double temperature) {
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
                temperature,
                base.biomePrecipitation(),
                base.bossBarActive(),
                base.highAltitude(),
                base.sheltered(),
                base.deepUnderground());
    }

    private static List<LibraryTrack> unequalTopKLibrary() {
        return List.of(
                SelectorFixtures.track(
                        "weight-high",
                        withTemperature(SelectorFixtures.forestDay(), 0.7),
                        TrackLengthBucket.MEDIUM),
                SelectorFixtures.track(
                        "weight-rain",
                        withTemperature(SelectorFixtures.forestDayRain(), 0.7),
                        TrackLengthBucket.MEDIUM),
                SelectorFixtures.track(
                        "weight-night",
                        withTemperature(SelectorFixtures.forestNightRain(), 0.7),
                        TrackLengthBucket.MEDIUM),
                SelectorFixtures.track(
                        "weight-mining",
                        withTemperature(SelectorFixtures.forestNightRainMining(), 0.7),
                        TrackLengthBucket.MEDIUM),
                SelectorFixtures.track(
                        "weight-cave",
                        withTemperature(SelectorFixtures.forestNightRainMining(), 0.7),
                        TrackLengthBucket.LONG),
                SelectorFixtures.track(
                        "weight-low",
                        withTemperature(worseForestNightRainMining(), 0.0),
                        TrackLengthBucket.SHORT));
    }
}
