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

import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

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
}
