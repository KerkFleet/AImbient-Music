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
