package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.select.RecencyHistory;
import com.kerkfleet.aimbientmusic.library.select.TrackSelector;

/**
 * Filename-tagged combat tracks must match Overworld combat.
 */
class GenericCombatFilenameMatchTest {

    private static final long SEED = 56L;

    @Test
    @DisplayName("TagParser.fromFileName medium_combat_x.wav matches Overworld combat")
    void filenameCombatTrackMatchesOverworldCombat() {
        TagParser.FilenameTags parsed = TagParser.fromFileName("medium_combat_x.wav");
        LibraryTrack track = new LibraryTrack(
                "medium_combat_x",
                Path.of("medium_combat_x.wav"),
                100_000L,
                parsed.bucket() == null ? TrackLengthBucket.MEDIUM : parsed.bucket(),
                parsed.tags(),
                false,
                true);
        TrackRequest request = overworldCombatRequest();
        TrackSelector selector = new TrackSelector(new Random(SEED));

        assertTrue(parsed.tags().inCombat());
        assertTrue(selector.score(request, track) > 0.0);
        LibraryTrack picked = selector.select(request, List.of(track), new RecencyHistory())
                .orElseThrow();
        assertEquals("medium_combat_x", picked.id());
    }

    private static TrackRequest overworldCombatRequest() {
        return new TrackRequest(
                new ContextFingerprint(
                        "overworld",
                        "minecraft:forest",
                        Set.of("forest"),
                        false,
                        "day",
                        "clear",
                        "combat",
                        true,
                        false,
                        null),
                TrackLengthBucket.MEDIUM,
                PlaybackPriority.COMBAT,
                true);
    }
}
