package com.kerkfleet.aimbientmusic.library.select;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Lane isolation, 4-rung specificity, location enforcement, and last-rung signal.
 */
class TrackSelectorLaneRungTest {

    private static final long SEED = 17_041L;

    private final TrackSelector selector = new TrackSelector(new Random(SEED));

    @Test
    @DisplayName("Ambient requests never select combat or boss tracks")
    void ambientNeverSelectsCombatOrBoss() {
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack combat = SelectorFixtures.track(
                "combat", SelectorFixtures.combat(), TrackLengthBucket.MEDIUM);
        LibraryTrack boss = SelectorFixtures.track(
                "boss", SelectorFixtures.boss(), TrackLengthBucket.MEDIUM);
        RecencyHistory recency = new RecencyHistory();

        assertTrue(selector.select(request, List.of(combat, boss), recency).isEmpty());
        assertTrue(selector.lastSelectionRung().isEmpty());

        LibraryTrack ambient = SelectorFixtures.track(
                "ambient", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        for (int i = 0; i < 40; i++) {
            LibraryTrack picked = selector.select(
                    request, List.of(combat, boss, ambient), recency).orElseThrow();
            assertEquals("ambient", picked.id());
        }
    }

    @Test
    @DisplayName("Combat and boss requests never select other lanes")
    void combatAndBossNeverSelectOtherLanes() {
        LibraryTrack ambient = SelectorFixtures.track(
                "ambient", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack combat = SelectorFixtures.track(
                "combat", SelectorFixtures.combat(), TrackLengthBucket.MEDIUM);
        LibraryTrack boss = SelectorFixtures.track(
                "boss", SelectorFixtures.boss(), TrackLengthBucket.MEDIUM);
        RecencyHistory recency = new RecencyHistory();

        for (int i = 0; i < 20; i++) {
            assertEquals("combat", selector.select(
                    SelectorFixtures.combatRequest(),
                    List.of(ambient, combat, boss),
                    recency).orElseThrow().id());
            assertEquals("boss", selector.select(
                    SelectorFixtures.bossRequest(),
                    List.of(ambient, combat, boss),
                    recency).orElseThrow().id());
        }
    }

    @Test
    @DisplayName("Empty lane keeps existing no-match fallback")
    void emptyLaneKeepsNoMatch() {
        TrackRequest combat = SelectorFixtures.combatRequest();
        LibraryTrack ambient = SelectorFixtures.track(
                "ambient", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);

        assertTrue(selector.select(combat, List.of(ambient), new RecencyHistory()).isEmpty());
        assertEquals(OptionalInt.empty(), selector.lastSelectionRung());
        assertTrue(selector.select(combat, List.of(), new RecencyHistory()).isEmpty());
    }

    @Test
    @DisplayName("Exact match beats tag overlap, category, and dimension fallback")
    void exactBeatsLooserRungs() {
        TrackRequest request = ambientForest();
        LibraryTrack exact = track("exact", forestTags("minecraft:forest", Set.of("minecraft:is_forest")));
        LibraryTrack overlap = track("overlap", forestTags("minecraft:birch_forest", Set.of("minecraft:is_forest")));
        LibraryTrack category = track("category", forestTags("minecraft:flower_forest", Set.of("woodland")));
        LibraryTrack dimension = track("dimension", plainsTags());

        assertEquals(1, selector.rungOf(request, exact));
        assertEquals(2, selector.rungOf(request, overlap));
        assertEquals(3, selector.rungOf(request, category));
        assertEquals(4, selector.rungOf(request, dimension));
        assertEquals("exact", pick(request, exact, overlap, category, dimension));
        assertEquals(OptionalInt.of(1), selector.lastSelectionRung());
    }

    @Test
    @DisplayName("Tag overlap beats category, and category beats dimension fallback")
    void overlapBeatsCategoryBeatsDimension() {
        TrackRequest request = ambientForest();
        LibraryTrack overlap = track("overlap", forestTags("minecraft:birch_forest", Set.of("minecraft:is_forest")));
        LibraryTrack category = track("category", forestTags("minecraft:flower_forest", Set.of("woodland")));
        LibraryTrack dimension = track("dimension", plainsTags());
        LibraryTrack untagged = SelectorFixtures.track(
                "untagged", SelectorFixtures.untagged(), TrackLengthBucket.MEDIUM);

        assertEquals("overlap", pick(request, overlap, category, dimension, untagged));
        assertEquals(OptionalInt.of(2), selector.lastSelectionRung());
        assertEquals("category", pick(request, category, dimension, untagged));
        assertEquals(OptionalInt.of(3), selector.lastSelectionRung());
        assertEquals("dimension", pick(request, dimension));
        assertEquals(OptionalInt.of(4), selector.lastSelectionRung());
    }

    @Test
    @DisplayName("Rung 2 top-K membership follows score order, then track id")
    void rungTwoTopKFollowsScoreThenTrackId() {
        ContextFingerprint requestContext = fingerprint(
                "minecraft:forest",
                Set.of("minecraft:is_forest", "minecraft:is_taiga", "forge:is_coniferous"),
                false,
                "exploring");
        TrackRequest request = SelectorFixtures.ambient(requestContext, TrackLengthBucket.MEDIUM);
        LibraryTrack highOverlap = track("high", withTimeWeather(fingerprint(
                "minecraft:birch_forest",
                Set.of("minecraft:is_forest", "minecraft:is_taiga", "forge:is_coniferous"),
                false,
                "exploring"), "night", "rain"));
        LibraryTrack higherScore = track("low", fingerprint(
                "minecraft:dark_forest",
                Set.of("minecraft:is_forest"),
                false,
                "exploring"));

        assertEquals(2, selector.rungOf(request, highOverlap));
        assertEquals(2, selector.rungOf(request, higherScore));
        assertTrue(TrackSelector.tagOverlapRatio(requestContext, highOverlap.tags())
                > TrackSelector.tagOverlapRatio(requestContext, higherScore.tags()));
        assertTrue(selector.score(request, higherScore) > selector.score(request, highOverlap),
                "tiebreakers can outscore a higher overlap; ranking must follow score");

        List<LibraryTrack> library = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            library.add(track("high-" + i, highOverlap.tags()));
        }
        library.add(higherScore);
        RecencyHistory recency = new RecencyHistory();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 80; i++) {
            seen.add(selector.select(request, library, recency).orElseThrow().id());
        }
        assertTrue(seen.contains("low"), "highest-score candidate must stay in the top K");
        assertTrue(seen.stream().noneMatch("high-5"::equals),
                "lowest score after id tiebreak must leave the top K");
        assertEquals(OptionalInt.of(2), selector.lastSelectionRung());
    }

    @Test
    @DisplayName("Broad dimension tags alone do not create rung 2")
    void broadDimensionTagsAloneDoNotCreateRungTwo() {
        ContextFingerprint requestContext = fingerprint(
                "minecraft:forest",
                Set.of("minecraft:is_overworld"),
                false,
                "exploring");
        TrackRequest request = SelectorFixtures.ambient(requestContext, TrackLengthBucket.MEDIUM);
        LibraryTrack broadOnly = track("broad", fingerprint(
                "minecraft:desert",
                Set.of("minecraft:is_overworld"),
                false,
                "exploring"));

        assertEquals(0.0, TrackSelector.tagOverlapRatio(requestContext, broadOnly.tags()));
        assertEquals(4, selector.rungOf(request, broadOnly));
        assertEquals("broad", pick(request, broadOnly));
        assertEquals(OptionalInt.of(4), selector.lastSelectionRung());
    }

    @Test
    @DisplayName("Rungs 1-3 exclude a different environment")
    void rungsOneToThreeExcludeDifferentEnvironment() {
        TrackRequest request = ambientForest();
        LibraryTrack caveExact = track("cave-exact", withEnvironment(
                forestTags("minecraft:forest", Set.of("minecraft:is_forest")),
                ContextFingerprint.ENVIRONMENT_CAVE,
                true,
                "exploring"));
        LibraryTrack surfaceOverlap = track("surface-overlap", forestTags(
                "minecraft:birch_forest", Set.of("minecraft:is_forest")));

        int caveRung = selector.rungOf(request, caveExact);
        assertTrue(caveRung != 1 && caveRung != 2 && caveRung != 3);
        assertEquals("surface-overlap", pick(request, caveExact, surfaceOverlap));
        assertEquals(OptionalInt.of(2), selector.lastSelectionRung());
    }

    @Test
    @DisplayName("Conflicting-location track plays only from rung 4 when no location match exists")
    void conflictingLocationPlaysOnlyFromRungFour() {
        TrackRequest request = ambientForest();
        LibraryTrack caveExact = track("cave-exact", withEnvironment(
                forestTags("minecraft:forest", Set.of("minecraft:is_forest")),
                ContextFingerprint.ENVIRONMENT_CAVE,
                true,
                "exploring"));

        assertEquals(4, selector.rungOf(request, caveExact));
        assertEquals("cave-exact", pick(request, caveExact));
        assertEquals(OptionalInt.of(4), selector.lastSelectionRung());
    }

    @Test
    @DisplayName("Legacy candidates derive environment from underground and swimming")
    void legacyCandidatesUseEnvironmentDerivation() {
        ContextFingerprint caveRequest = new ContextFingerprint(
                "overworld",
                "minecraft:dripstone_caves",
                Set.of("cave"),
                true,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
        TrackRequest request = SelectorFixtures.ambient(caveRequest, TrackLengthBucket.MEDIUM);
        LibraryTrack legacyCave = SelectorFixtures.track(
                "legacy-cave",
                new ContextFingerprint(
                        "overworld",
                        "minecraft:dripstone_caves",
                        Set.of("cave"),
                        true,
                        "day",
                        "clear",
                        "exploring",
                        false,
                        false,
                        null),
                TrackLengthBucket.MEDIUM);
        LibraryTrack legacySwim = SelectorFixtures.track(
                "legacy-swim",
                new ContextFingerprint(
                        "overworld",
                        "minecraft:dripstone_caves",
                        Set.of("cave"),
                        false,
                        "day",
                        "clear",
                        "swimming",
                        false,
                        false,
                        null),
                TrackLengthBucket.MEDIUM);
        LibraryTrack legacySurface = SelectorFixtures.track(
                "legacy-surface", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);

        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, TrackSelector.environmentOf(legacyCave.tags()));
        assertEquals(
                ContextFingerprint.ENVIRONMENT_UNDERWATER,
                TrackSelector.environmentOf(legacySwim.tags()));
        assertEquals(
                ContextFingerprint.ENVIRONMENT_SURFACE,
                TrackSelector.environmentOf(legacySurface.tags()));
        assertEquals(1, selector.rungOf(request, legacyCave));
        assertEquals(4, selector.rungOf(request, legacySwim));
        assertEquals("legacy-cave", pick(request, legacyCave, legacySwim, legacySurface));
    }

    @Test
    @DisplayName("Tiebreakers only reorder inside the chosen rung")
    void tiebreakersStayInsideChosenRung() {
        TrackRequest request = ambientForest();
        LibraryTrack exactNight = track("exact-night", withTimeWeather(
                forestTags("minecraft:forest", Set.of("minecraft:is_forest")), "night", "rain"));
        LibraryTrack overlapDay = track("overlap-day", forestTags(
                "minecraft:birch_forest", Set.of("minecraft:is_forest")));

        assertEquals(1, selector.rungOf(request, exactNight));
        assertEquals(2, selector.rungOf(request, overlapDay));
        assertTrue(selector.score(request, exactNight) > selector.score(request, overlapDay));
        assertEquals("exact-night", pick(request, exactNight, overlapDay));
        assertEquals(OptionalInt.of(1), selector.lastSelectionRung());
    }

    @Test
    @DisplayName("UNKNOWN biome category never matches on rung 3")
    void unknownCategoryNeverMatches() {
        ContextFingerprint requestContext = fingerprint(
                "mod:mystery", Set.of("mod:mystery_tag"), false, "exploring");
        TrackRequest request = SelectorFixtures.ambient(requestContext, TrackLengthBucket.MEDIUM);
        LibraryTrack otherUnknown = track("other", fingerprint(
                "mod:other_mystery", Set.of("mod:other_tag"), false, "exploring"));

        assertEquals(4, selector.rungOf(request, otherUnknown));
    }

    @Test
    @DisplayName("Last selection exposes rung 1-4 or no-match")
    void lastSelectionExposesRungOrNoMatch() {
        TrackRequest request = ambientForest();
        LibraryTrack exact = track("exact", forestTags("minecraft:forest", Set.of("minecraft:is_forest")));
        LibraryTrack overlap = track("overlap", forestTags("minecraft:birch_forest", Set.of("minecraft:is_forest")));
        LibraryTrack category = track("category", forestTags("minecraft:flower_forest", Set.of("woodland")));
        LibraryTrack dimension = track("dimension", plainsTags());

        selector.select(request, List.of(exact), new RecencyHistory());
        assertEquals(OptionalInt.of(1), selector.lastSelectionRung());
        selector.select(request, List.of(overlap), new RecencyHistory());
        assertEquals(OptionalInt.of(2), selector.lastSelectionRung());
        selector.select(request, List.of(category), new RecencyHistory());
        assertEquals(OptionalInt.of(3), selector.lastSelectionRung());
        selector.select(request, List.of(dimension), new RecencyHistory());
        assertEquals(OptionalInt.of(4), selector.lastSelectionRung());
        selector.select(request, List.of(), new RecencyHistory());
        assertEquals(OptionalInt.empty(), selector.lastSelectionRung());
        assertFalse(selector.lastSelectionRung().isPresent());
    }

    @Test
    @DisplayName("Fixed-seed top-K stays deterministic on the chosen rung")
    void fixedSeedTopKIsDeterministic() {
        TrackRequest request = ambientForest();
        List<LibraryTrack> library = List.of(
                track("a", forestTags("minecraft:forest", Set.of("minecraft:is_forest"))),
                track("b", forestTags("minecraft:forest", Set.of("minecraft:is_forest"))),
                track("c", forestTags("minecraft:forest", Set.of("minecraft:is_forest"))));

        List<String> first = draw(new TrackSelector(new Random(SEED)), library, request);
        List<String> second = draw(new TrackSelector(new Random(SEED)), library, request);
        assertEquals(first, second);
    }

    private String pick(TrackRequest request, LibraryTrack... tracks) {
        return selector.select(request, List.of(tracks), new RecencyHistory()).orElseThrow().id();
    }

    private static TrackRequest ambientForest() {
        return SelectorFixtures.ambient(
                forestTags("minecraft:forest", Set.of("minecraft:is_forest")),
                TrackLengthBucket.MEDIUM);
    }

    private static LibraryTrack track(String id, ContextFingerprint tags) {
        return SelectorFixtures.track(id, tags, TrackLengthBucket.MEDIUM);
    }

    private static ContextFingerprint forestTags(String biomeId, Set<String> tags) {
        return fingerprint(biomeId, tags, false, "exploring");
    }

    private static ContextFingerprint plainsTags() {
        return fingerprint("minecraft:plains", Set.of("minecraft:is_plains"), false, "exploring");
    }

    private static ContextFingerprint fingerprint(
            String biomeId, Set<String> tags, boolean underground, String activity) {
        return new ContextFingerprint(
                "overworld",
                biomeId,
                tags,
                underground,
                "day",
                "clear",
                activity,
                false,
                false,
                null);
    }

    private static ContextFingerprint withEnvironment(
            ContextFingerprint base, String environment, boolean underground, String activity) {
        return new ContextFingerprint(
                base.dimension(),
                base.biomeId(),
                base.biomeTags(),
                underground,
                base.timeOfDay(),
                base.weather(),
                activity,
                base.inCombat(),
                base.nearBoss(),
                base.structureId(),
                base.bossEntityId(),
                environment,
                base.biomeTemperature(),
                base.biomePrecipitation(),
                base.bossBarActive(),
                base.highAltitude(),
                base.sheltered(),
                base.deepUnderground());
    }

    private static ContextFingerprint withTimeWeather(
            ContextFingerprint base, String timeOfDay, String weather) {
        return new ContextFingerprint(
                base.dimension(),
                base.biomeId(),
                base.biomeTags(),
                base.underground(),
                timeOfDay,
                weather,
                base.activity(),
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

    private static List<String> draw(
            TrackSelector selector,
            List<LibraryTrack> library,
            TrackRequest request) {
        RecencyHistory recency = new RecencyHistory();
        ArrayList<String> ids = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            ids.add(selector.select(request, library, recency).orElseThrow().id());
        }
        return ids;
    }
}
