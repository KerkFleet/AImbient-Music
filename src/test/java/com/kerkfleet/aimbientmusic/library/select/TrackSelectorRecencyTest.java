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

import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Spec 2 DW-12: last-N recency exclude, relax, and fixed-seed sequences.
 */
class TrackSelectorRecencyTest {

    private static final long SEED = 12_012L;

    @Test
    @DisplayName("With alternatives, none of the last N tracks is chosen")
    void lastNTracksAreExcludedWhenAlternativesExist() {
        TrackSelector selector = new TrackSelector(new Random(SEED), 6, 5, 0.0);
        List<LibraryTrack> library = matchingLibrary(8);
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        RecencyHistory recency = new RecencyHistory();

        List<String> played = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            LibraryTrack picked = selector.select(request, library, recency).orElseThrow();
            recency.record(picked.id());
            played.add(picked.id());
        }
        Set<String> lastFive = new HashSet<>(played);
        LibraryTrack next = selector.select(request, library, recency).orElseThrow();
        assertFalse(lastFive.contains(next.id()));
    }

    @Test
    @DisplayName("When no alternative remains, recency N relaxes and a recent track can play")
    void recencyRelaxesWhenNoAlternativeExists() {
        TrackSelector selector = new TrackSelector(new Random(SEED), 6, 5, 0.0);
        LibraryTrack only = SelectorFixtures.track(
                "only", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        RecencyHistory recency = new RecencyHistory();
        recency.record("only");

        LibraryTrack picked = selector.select(request, List.of(only), recency).orElseThrow();
        assertEquals("only", picked.id());
    }

    @Test
    @DisplayName("A track played 6-20 ago stays eligible and is penalized versus a never-played match")
    void playFromSixToTwentyAgoStaysEligibleAndIsPenalized() {
        TrackSelector selector = new TrackSelector(new Random(SEED), 6, 5, 0.0);
        LibraryTrack recent = SelectorFixtures.track(
                "recent", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack fresh = SelectorFixtures.track(
                "fresh", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        List<LibraryTrack> library = List.of(recent, fresh);
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);

        assertEquals(selector.score(request, recent), selector.score(request, fresh));
        assertEquals(1.0, selector.recencyFactor(0));
        assertEquals(1.0, selector.recencyFactor(5));
        assertEquals(0.55, selector.recencyFactor(6), 1.0e-12);
        assertEquals(0.97, selector.recencyFactor(20), 1.0e-12);
        assertEquals(1.0, selector.recencyFactor(21));

        assertPenalizedButEligible(selector, library, request, 6);
        assertPenalizedButEligible(selector, library, request, 20);
        assertTrue(selector.recencyFactor(6) < selector.recencyFactor(20),
                "penalty must decay between age 6 and age 20");
    }

    @Test
    @DisplayName("Relaxed last-N tracks get age-proportional penalties")
    void relaxedWindowAppliesAgeProportionalPenalty() {
        TrackSelector selector = new TrackSelector(new Random(SEED), 6, 5, 0.0);
        assertEquals(0.55, selector.relaxedRecencyFactor(1), 1.0e-12);
        assertEquals(0.64, selector.relaxedRecencyFactor(2), 1.0e-12);
        assertEquals(0.73, selector.relaxedRecencyFactor(3), 1.0e-12);
        assertEquals(0.82, selector.relaxedRecencyFactor(4), 1.0e-12);
        assertEquals(0.91, selector.relaxedRecencyFactor(5), 1.0e-12);
        assertEquals(1.0, selector.relaxedRecencyFactor(0));
        assertTrue(selector.relaxedRecencyFactor(2) > selector.relaxedRecencyFactor(1),
                "an older play must outrank a newer play with the same score");

        LibraryTrack newer = SelectorFixtures.track(
                "newer", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        LibraryTrack older = SelectorFixtures.track(
                "older", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        RecencyHistory recency = new RecencyHistory();
        recency.record("older");
        recency.record("newer");

        assertEquals(2, recency.playsAgo("older"));
        assertEquals(1, recency.playsAgo("newer"));
        assertTrue(recency.isWithinLast("older", 5));
        assertTrue(recency.isWithinLast("newer", 5));

        LibraryTrack picked = selector.select(request, List.of(newer, older), recency).orElseThrow();
        assertEquals("older", picked.id(),
                "window relaxes only far enough to admit the older play");

        LibraryTrack only = SelectorFixtures.track(
                "only", SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);
        RecencyHistory onlyHistory = new RecencyHistory();
        onlyHistory.record("only");
        assertEquals("only", selector.select(request, List.of(only), onlyHistory).orElseThrow().id());
    }

    @Test
    @DisplayName("The same seed produces identical recency sequences")
    void sameSeedProducesIdenticalSequences() {
        List<LibraryTrack> library = matchingLibrary(8);
        TrackRequest request = SelectorFixtures.ambient(
                SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM);

        List<String> first = playSequence(new TrackSelector(new Random(SEED)), library, request);
        List<String> second = playSequence(new TrackSelector(new Random(SEED)), library, request);

        assertEquals(first, second);
        assertTrue(first.size() >= 12);
    }

    private static void assertPenalizedButEligible(
            TrackSelector selector,
            List<LibraryTrack> library,
            TrackRequest request,
            int playsAgo) {
        RecencyHistory recency = historyWithPlayAge("recent", playsAgo);
        assertEquals(playsAgo, recency.playsAgo("recent"));
        assertFalse(recency.isWithinLast("recent", 5));
        assertEquals(0, recency.playsAgo("fresh"));

        LibraryTrack recent = library.get(0);
        LibraryTrack fresh = library.get(1);
        double raw = selector.score(request, recent);
        double recentPenalized = selector.penalizedScore(request, recent, recency);
        double freshPenalized = selector.penalizedScore(request, fresh, recency);
        double factor = selector.recencyFactor(playsAgo);
        assertTrue(factor < 1.0, "age " + playsAgo + " must apply a recency penalty");
        assertEquals(raw, freshPenalized);
        assertEquals(raw * factor, recentPenalized);
        assertTrue(recentPenalized < freshPenalized,
                "penalized score must drop for a play " + playsAgo + " ago");

        int draws = 400;
        int recentCount = 0;
        for (int i = 0; i < draws; i++) {
            String id = selector.select(request, library, recency).orElseThrow().id();
            if ("recent".equals(id)) {
                recentCount++;
            }
        }

        assertTrue(recentCount > 0, "track played " + playsAgo + " ago must stay eligible");
    }

    private static RecencyHistory historyWithPlayAge(String trackId, int playsAgo) {
        RecencyHistory recency = new RecencyHistory();
        recency.record(trackId);
        for (int i = 1; i < playsAgo; i++) {
            recency.record("filler-" + playsAgo + "-" + i);
        }
        return recency;
    }

    private static List<String> playSequence(
            TrackSelector selector, List<LibraryTrack> library, TrackRequest request) {
        RecencyHistory recency = new RecencyHistory();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            LibraryTrack picked = selector.select(request, library, recency).orElseThrow();
            recency.record(picked.id());
            ids.add(picked.id());
        }
        return ids;
    }

    private static List<LibraryTrack> matchingLibrary(int count) {
        List<LibraryTrack> tracks = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            tracks.add(SelectorFixtures.track(
                    "match-" + i, SelectorFixtures.forestDay(), TrackLengthBucket.MEDIUM));
        }
        return tracks;
    }
}
