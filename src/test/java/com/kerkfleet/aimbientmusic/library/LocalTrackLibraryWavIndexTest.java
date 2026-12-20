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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Approved plan: LocalTrackLibrary indexes user-dropped and BYOK {@code .wav} files.
 */
class LocalTrackLibraryWavIndexTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("User-dropped WAV files are indexed with duration, tags, and local true")
    void userDroppedWavIsIndexed() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticWav.write(tracks.resolve("drop-in.wav"), 52_000L);
        Files.writeString(tracks.resolve("drop-in.json"), """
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

        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();
        LibraryTrack track = library.findTrack("drop-in").orElseThrow();
        assertEquals(52_000L, track.durationMillis());
        assertEquals(TrackLengthBucket.SHORT, track.bucket());
        assertEquals("minecraft:forest", track.tags().biomeId());
        assertTrue(track.local());
        assertTrue(track.file().getFileName().toString().endsWith(".wav"));
        String index = Files.readString(tracks.resolve("library-index.json"), StandardCharsets.UTF_8);
        assertTrue(index.contains("drop-in.wav"));
        assertFalse(index.contains("drop-in.ogg"));
        library.close();
    }

    @Test
    @DisplayName("BYOK WAV files index beside existing OGG files")
    void byokWavAndOggIndexTogether() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("keep.ogg"), 58_000L);
        SyntheticWav.write(tracks.resolve("byok-local.wav"), 100_000L);
        Files.writeString(tracks.resolve("byok-local.json"), """
                {
                  "dimension": "minecraft:overworld",
                  "biomeId": "minecraft:cherry_grove",
                  "biomeTags": ["forest"],
                  "underground": false,
                  "timeOfDay": "dusk",
                  "weather": "clear",
                  "activity": "exploring",
                  "inCombat": false,
                  "nearBoss": false,
                  "structureId": null
                }
                """, StandardCharsets.UTF_8);

        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();
        LibraryTrack ogg = library.findTrack("keep").orElseThrow();
        LibraryTrack wav = library.findTrack("byok-local").orElseThrow();
        assertEquals(58_000L, ogg.durationMillis());
        assertTrue(ogg.file().getFileName().toString().endsWith(".ogg"));
        assertEquals(100_000L, wav.durationMillis());
        assertEquals("minecraft:cherry_grove", wav.tags().biomeId());
        assertTrue(wav.local());
        library.close();
    }

    @Test
    @DisplayName("Unreadable or non-PCM WAV files are skipped")
    void unreadableWavIsSkipped() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        Files.writeString(tracks.resolve("bad.wav"), "not-wav", StandardCharsets.UTF_8);
        Files.write(tracks.resolve("eight.wav"), SyntheticWav.unsupportedEncodingBytes());
        SyntheticOgg.write(tracks.resolve("ok.ogg"), 52_000L);

        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();
        assertTrue(library.findTrack("ok").isPresent());
        assertTrue(library.findTrack("bad").isEmpty());
        assertTrue(library.findTrack("eight").isEmpty());
        library.close();
    }

    private static LocalTrackLibrary newLibrary(Path tracks) {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        return new LocalTrackLibrary(tracks, 500L * 1024L * 1024L, clock, false);
    }
}
