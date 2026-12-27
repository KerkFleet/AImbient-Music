package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Spec 2 DW-9: folder import of untagged and tagged {@code .ogg} files.
 */
class LibraryFolderImportTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Plain ogg files with no metadata are indexed with neutral tags")
    void plainOggFilesAreIndexedWithNeutralTags() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("drop-in.ogg"), 52_000L);

        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        LibraryTrack track = library.findTrack("drop-in").orElseThrow();
        assertEquals(52_000L, track.durationMillis());
        assertEquals(TrackLengthBucket.SHORT, track.bucket());
        assertEquals("", track.tags().biomeId());
        assertEquals("", track.tags().activity());
        assertTrue(track.local());
        assertFalse(track.pinned());
        library.close();
    }

    @Test
    @DisplayName("Same-name JSON tags and filename tags are kept")
    void taggedFilesKeepTags() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("json-tagged.ogg"), 100_000L);
        Files.writeString(tracks.resolve("json-tagged.json"), """
                {
                  "dimension": "overworld",
                  "biomeId": "minecraft:forest",
                  "biomeTags": ["forest"],
                  "underground": false,
                  "timeOfDay": "day",
                  "weather": "rain",
                  "activity": "exploring",
                  "inCombat": false,
                  "nearBoss": false,
                  "structureId": null
                }
                """, StandardCharsets.UTF_8);
        SyntheticOgg.write(tracks.resolve("medium_combat_fight.ogg"), 110_000L);

        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        LibraryTrack jsonTagged = library.findTrack("json-tagged").orElseThrow();
        assertEquals("minecraft:forest", jsonTagged.tags().biomeId());
        assertEquals(Set.of("forest"), jsonTagged.tags().biomeTags());
        assertEquals("rain", jsonTagged.tags().weather());
        assertEquals("exploring", jsonTagged.tags().activity());
        assertEquals(TrackLengthBucket.MEDIUM, jsonTagged.bucket());

        LibraryTrack named = library.findTrack("medium_combat_fight").orElseThrow();
        assertEquals(TrackLengthBucket.MEDIUM, named.bucket());
        assertEquals("combat", named.tags().activity());
        assertTrue(named.tags().inCombat());
        library.close();
    }

    @Test
    @DisplayName("Packaged camelCase sidecars keep tagged lanes and locations selectable")
    void packagedCamelCaseSidecarsAreSelectableInTaggedLanesAndLocations() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        writePackSidecar(tracks, "pack-forest.ogg", forestSidecar());
        writePackSidecar(tracks, "pack-cave.ogg", caveSidecar());
        writePackSidecar(tracks, "pack-combat.ogg", combatSidecar());
        writePackSidecar(tracks, "pack-boss.ogg", bossSidecar());
        SyntheticOgg.write(tracks.resolve("pack-plain.ogg"), 100_000L);

        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        LibraryTrack forest = library.findTrack("pack-forest").orElseThrow();
        assertEquals("minecraft:forest", forest.tags().biomeId());
        assertEquals(Set.of("forest"), forest.tags().biomeTags());
        assertEquals("day", forest.tags().timeOfDay());
        assertEquals(TrackLengthBucket.MEDIUM, forest.bucket());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, forest.tags().environment());

        LibraryTrack cave = library.findTrack("pack-cave").orElseThrow();
        assertTrue(cave.tags().underground());
        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, cave.tags().environment());
        assertEquals(Set.of("cave"), cave.tags().biomeTags());

        LibraryTrack combat = library.findTrack("pack-combat").orElseThrow();
        assertTrue(combat.tags().inCombat());
        assertFalse(combat.tags().nearBoss());

        LibraryTrack boss = library.findTrack("pack-boss").orElseThrow();
        assertTrue(boss.tags().nearBoss());

        LibraryTrack plain = library.findTrack("pack-plain").orElseThrow();
        assertEquals("", plain.tags().biomeId());
        assertTrue(plain.tags().biomeTags().isEmpty());

        LibraryTrack forestPick = library.select(ambientForest()).orElseThrow();
        assertEquals("pack-forest", forestPick.id());
        assertEquals(1, library.lastSelectionRung().orElseThrow());

        LibraryTrack cavePick = library.select(ambientCave()).orElseThrow();
        assertEquals("pack-cave", cavePick.id());
        assertEquals(1, library.lastSelectionRung().orElseThrow());

        LibraryTrack combatPick = library.select(combatRequest()).orElseThrow();
        assertEquals("pack-combat", combatPick.id());

        LibraryTrack bossPick = library.select(bossRequest()).orElseThrow();
        assertEquals("pack-boss", bossPick.id());
        library.close();
    }

    @Test
    @DisplayName("Snake_case-only sidecar does not keep combat flags or biome tags")
    void snakeCaseSidecarDoesNotKeepLaneOrLocationTags() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        writePackSidecar(tracks, "snake-combat.ogg", """
                {
                  "schema_version": 1,
                  "dimension": "minecraft:overworld",
                  "biome": "minecraft:forest",
                  "biome_tags": ["forest"],
                  "underground": false,
                  "time_of_day": "day",
                  "weather": "clear",
                  "activity": "exploring",
                  "in_combat": true,
                  "boss": false,
                  "environment": "SURFACE",
                  "length_bucket": "MEDIUM"
                }
                """);
        writePackSidecar(tracks, "pack-combat.ogg", combatSidecar());

        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        LibraryTrack snake = library.findTrack("snake-combat").orElseThrow();
        assertTrue(snake.tags().biomeTags().isEmpty());
        assertEquals("", snake.tags().timeOfDay());
        assertFalse(snake.tags().inCombat());
        assertFalse(snake.tags().nearBoss());

        LibraryTrack combatPick = library.select(combatRequest()).orElseThrow();
        assertEquals("pack-combat", combatPick.id());
        library.close();
    }

    @Test
    @DisplayName("Very short and very long files derive a bucket from duration")
    void shortAndLongFilesDeriveBucketFromDuration() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("tiny.ogg"), 2_000L);
        SyntheticOgg.write(tracks.resolve("epic.ogg"), 240_000L);

        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        assertEquals(TrackLengthBucket.SHORT, library.findTrack("tiny").orElseThrow().bucket());
        assertEquals(TrackLengthBucket.EXTENDED, library.findTrack("epic").orElseThrow().bucket());
        library.close();
    }

    @Test
    @DisplayName("Vorbis stream info reports the fixture duration")
    void vorbisStreamInfoReportsDuration() throws Exception {
        Path ogg = SyntheticOgg.write(tempDir.resolve("tone.ogg"), 95_000L);
        assertEquals(95_000L, VorbisDurationReader.durationMillis(ogg));
    }

    private static LocalTrackLibrary newLibrary(Path tracks) {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        return new LocalTrackLibrary(tracks, 500L * 1024L * 1024L, clock, false);
    }

    private static void writePackSidecar(Path tracks, String fileName, String json) throws Exception {
        SyntheticOgg.write(tracks.resolve(fileName), 100_000L);
        String base = fileName.substring(0, fileName.length() - 4);
        Files.writeString(tracks.resolve(base + ".json"), json, StandardCharsets.UTF_8);
    }

    private static String forestSidecar() {
        return """
                {
                  "dimension": "minecraft:overworld",
                  "biomeId": "minecraft:forest",
                  "biomeTags": ["forest"],
                  "underground": false,
                  "timeOfDay": "day",
                  "weather": "clear",
                  "activity": "exploring",
                  "inCombat": false,
                  "nearBoss": false,
                  "structureId": null,
                  "bossEntityId": "",
                  "environment": "SURFACE",
                  "bucket": "MEDIUM"
                }
                """;
    }

    private static String caveSidecar() {
        return """
                {
                  "dimension": "minecraft:overworld",
                  "biomeId": "minecraft:dripstone_caves",
                  "biomeTags": ["cave"],
                  "underground": true,
                  "timeOfDay": "day",
                  "weather": "clear",
                  "activity": "exploring",
                  "inCombat": false,
                  "nearBoss": false,
                  "structureId": null,
                  "bossEntityId": "",
                  "environment": "CAVE",
                  "bucket": "MEDIUM"
                }
                """;
    }

    private static String combatSidecar() {
        return """
                {
                  "dimension": "minecraft:overworld",
                  "biomeId": "minecraft:forest",
                  "biomeTags": ["forest"],
                  "underground": false,
                  "timeOfDay": "day",
                  "weather": "clear",
                  "activity": "combat",
                  "inCombat": true,
                  "nearBoss": false,
                  "structureId": null,
                  "bossEntityId": "",
                  "environment": "SURFACE",
                  "bucket": "MEDIUM"
                }
                """;
    }

    private static String bossSidecar() {
        return """
                {
                  "dimension": "minecraft:overworld",
                  "biomeId": "minecraft:forest",
                  "biomeTags": ["forest"],
                  "underground": false,
                  "timeOfDay": "day",
                  "weather": "clear",
                  "activity": "boss",
                  "inCombat": true,
                  "nearBoss": true,
                  "structureId": null,
                  "bossEntityId": "minecraft:ender_dragon",
                  "environment": "SURFACE",
                  "bucket": "MEDIUM"
                }
                """;
    }

    private static TrackRequest ambientForest() {
        return new TrackRequest(forestContext(), TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static TrackRequest ambientCave() {
        return new TrackRequest(caveContext(), TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static TrackRequest combatRequest() {
        return new TrackRequest(combatContext(), TrackLengthBucket.MEDIUM, PlaybackPriority.COMBAT, false);
    }

    private static TrackRequest bossRequest() {
        return new TrackRequest(bossContext(), TrackLengthBucket.MEDIUM, PlaybackPriority.BOSS, false);
    }

    private static ContextFingerprint forestContext() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    private static ContextFingerprint caveContext() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:dripstone_caves",
                Set.of("cave"),
                true,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    private static ContextFingerprint combatContext() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "day",
                "clear",
                "combat",
                true,
                false,
                null);
    }

    private static ContextFingerprint bossContext() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "day",
                "clear",
                "boss",
                true,
                true,
                null);
    }
}
