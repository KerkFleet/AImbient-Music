package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.select.RecencyHistory;
import com.kerkfleet.aimbientmusic.library.select.TrackSelector;

/**
 * Local filename and sidecar {@code combat} tags still select combat tracks.
 */
class CombatTagLaneRegressionTest {

    private static final long SEED = 57L;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Filename combat tag still selects the combat track")
    void filenameCombatTagSelectsCombatTrack() {
        TagParser.FilenameTags parsed = TagParser.fromFileName("medium_combat_lane.wav");
        LibraryTrack track = track("medium_combat_lane", parsed.tags());
        TrackSelector selector = new TrackSelector(new Random(SEED));

        assertEquals("combat", parsed.tags().activity());
        assertTrue(parsed.tags().inCombat());
        LibraryTrack picked = selector.select(combatRequest(), List.of(track), new RecencyHistory())
                .orElseThrow();
        assertEquals("medium_combat_lane", picked.id());
    }

    @Test
    @DisplayName("JSON sidecar combat tag still selects the combat track")
    void jsonSidecarCombatTagSelectsCombatTrack() throws Exception {
        Path json = tempDir.resolve("sidecar-combat.json");
        Files.writeString(json, """
                {
                  "dimension": "",
                  "biomeId": "",
                  "activity": "combat",
                  "inCombat": false,
                  "nearBoss": false
                }
                """, StandardCharsets.UTF_8);
        ContextFingerprint tags = TagParser.fromJsonFile(json);
        LibraryTrack track = track("sidecar-combat", tags);
        TrackSelector selector = new TrackSelector(new Random(SEED));

        assertEquals("combat", tags.activity());
        LibraryTrack picked = selector.select(combatRequest(), List.of(track), new RecencyHistory())
                .orElseThrow();
        assertEquals("sidecar-combat", picked.id());
    }

    @Test
    @DisplayName("Properties sidecar combat tag still selects the combat track")
    void propertiesSidecarCombatTagSelectsCombatTrack() throws Exception {
        Path properties = tempDir.resolve("props-combat.properties");
        Files.writeString(properties, """
                currentActivity=combat
                inCombat=false
                """, StandardCharsets.UTF_8);
        ContextFingerprint tags = TagParser.fromProperties(properties);
        LibraryTrack track = track("props-combat", tags);
        TrackSelector selector = new TrackSelector(new Random(SEED));

        assertEquals("combat", tags.activity());
        LibraryTrack picked = selector.select(combatRequest(), List.of(track), new RecencyHistory())
                .orElseThrow();
        assertEquals("props-combat", picked.id());
    }

    private static LibraryTrack track(String id, ContextFingerprint tags) {
        return new LibraryTrack(
                id,
                Path.of(id + ".wav"),
                100_000L,
                TrackLengthBucket.MEDIUM,
                tags,
                false,
                true);
    }

    private static TrackRequest combatRequest() {
        return new TrackRequest(
                new ContextFingerprint(
                        "overworld",
                        "minecraft:forest",
                        Set.of("forest"),
                        false,
                        "day",
                        "clear",
                        "exploring",
                        true,
                        false,
                        null),
                TrackLengthBucket.MEDIUM,
                PlaybackPriority.COMBAT,
                true);
    }
}
