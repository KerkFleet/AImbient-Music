package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Spec 2 DW-10: cache-cap eviction removes LRU remote tracks and never pinned or local tracks.
 */
class LibraryCacheEvictionTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Over-cap eviction removes least-recently-played remote tracks only")
    void evictsLeastRecentlyPlayedRemoteTracks() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("remote-old.ogg"), 50_000L, 4_000);
        SyntheticOgg.write(tracks.resolve("remote-new.ogg"), 50_000L, 4_000);
        SyntheticOgg.write(tracks.resolve("local-user.ogg"), 50_000L, 4_000);
        SyntheticOgg.write(tracks.resolve("remote-pinned.ogg"), 50_000L, 4_000);

        long capBytes = 13_000L;
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        LocalTrackLibrary library = new LocalTrackLibrary(tracks, capBytes, clock, false);
        library.scanNow();

        library.setCacheFlags("remote-old", false, false);
        library.setCacheFlags("remote-new", false, false);
        library.setCacheFlags("local-user", true, false);
        library.setCacheFlags("remote-pinned", false, true);
        library.recordPlayed("remote-new");
        library.enforceCacheCap();

        assertFalse(library.findTrack("remote-old").isPresent());
        assertFalse(Files.exists(tracks.resolve("remote-old.ogg")));
        assertTrue(library.findTrack("remote-new").isPresent());
        assertTrue(library.findTrack("local-user").isPresent());
        assertTrue(library.findTrack("remote-pinned").isPresent());
        assertTrue(Files.exists(tracks.resolve("local-user.ogg")));
        assertTrue(Files.exists(tracks.resolve("remote-pinned.ogg")));
        library.close();
    }

    @Test
    @DisplayName("Local tracks stay even when they alone exceed the cache cap")
    void localTracksAreNeverEvicted() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("keep-a.ogg"), 50_000L, 8_000);
        SyntheticOgg.write(tracks.resolve("keep-b.ogg"), 50_000L, 8_000);

        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        LocalTrackLibrary library = new LocalTrackLibrary(tracks, 1_000L, clock, false);
        library.scanNow();
        library.enforceCacheCap();

        assertTrue(library.findTrack("keep-a").isPresent());
        assertTrue(library.findTrack("keep-b").isPresent());
        library.close();
    }
}
