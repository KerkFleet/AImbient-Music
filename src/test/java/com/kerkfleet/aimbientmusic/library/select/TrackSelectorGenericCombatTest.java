package com.kerkfleet.aimbientmusic.library.select;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
 * Generic combat tracks with a blank dimension must play in any dimension.
 * Explicit foreign dimensions stay excluded.
 */
class TrackSelectorGenericCombatTest {

    private static final long SEED = 55L;

    private final TrackSelector selector = new TrackSelector(new Random(SEED));

    @Test
    @DisplayName("Blank-dimension inCombat track matches Overworld combat")
    void blankDimensionInCombatTrackMatchesOverworldCombat() {
        TrackRequest request = SelectorFixtures.combatRequest();
        LibraryTrack generic = SelectorFixtures.track(
                "generic-combat", blankDimensionCombat(), TrackLengthBucket.MEDIUM);

        assertTrue(selector.score(request, generic) > 0.0);
        LibraryTrack picked = selector.select(request, List.of(generic), new RecencyHistory())
                .orElseThrow();
        assertEquals("generic-combat", picked.id());
    }

    @Test
    @DisplayName("Explicit minecraft:the_nether combat track stays excluded in the Overworld")
    void netherCombatTrackStaysExcludedInOverworld() {
        TrackRequest request = SelectorFixtures.combatRequest();
        LibraryTrack nether = SelectorFixtures.track(
                "nether-combat", netherCombat(), TrackLengthBucket.MEDIUM);
        LibraryTrack generic = SelectorFixtures.track(
                "generic-combat", blankDimensionCombat(), TrackLengthBucket.MEDIUM);

        assertEquals(0.0, selector.score(request, nether));
        assertTrue(selector.select(request, List.of(nether), new RecencyHistory()).isEmpty());
        LibraryTrack picked = selector.select(
                request, List.of(nether, generic), new RecencyHistory()).orElseThrow();
        assertEquals("generic-combat", picked.id());
    }

    private static ContextFingerprint blankDimensionCombat() {
        return new ContextFingerprint(
                "",
                "",
                Set.of(),
                false,
                "",
                "",
                "combat",
                true,
                false,
                null);
    }

    private static ContextFingerprint netherCombat() {
        return new ContextFingerprint(
                "minecraft:the_nether",
                "minecraft:nether_wastes",
                Set.of("nether"),
                false,
                "day",
                "clear",
                "combat",
                true,
                false,
                null);
    }
}
