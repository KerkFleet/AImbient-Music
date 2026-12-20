package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Spec 2 DW-8: index scan, zero disk churn, incremental updates, properties migration.
 */
class TrackIndexNoDiskChurnTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Startup scan builds the index from tracks on disk")
    void startupScanBuildsIndex() throws IOException {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("ambient.ogg"), 95_000L);

        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        assertEquals(1, library.indexedTracks().size());
        assertEquals("ambient", library.indexedTracks().get(0).id());
        assertTrue(Files.isRegularFile(tracks.resolve(TrackIndex.INDEX_FILE_NAME)));
        library.close();
    }

    @Test
    @DisplayName("1000 selections and recordPlayed calls write nothing in the tracks directory")
    void selectionsAndRecordPlayedCauseZeroWrites() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("ambient.ogg"), 95_000L);
        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        Map<String, FileSnapshot> before = snapshot(tracks);
        TrackRequest request = request();
        for (int i = 0; i < 1000; i++) {
            library.select(request);
            library.recordPlayed("ambient");
        }
        Map<String, FileSnapshot> after = snapshot(tracks);

        assertEquals(before, after);
        library.close();
    }

    @Test
    @DisplayName("Incremental scan picks up added and removed ogg files")
    void incrementalAddAndRemoveArePickedUp() throws IOException {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("first.ogg"), 50_000L);
        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();
        assertEquals(1, library.indexedTracks().size());

        SyntheticOgg.write(tracks.resolve("second.ogg"), 100_000L);
        library.scanIncremental();
        assertEquals(2, library.indexedTracks().size());
        assertTrue(library.findTrack("second").isPresent());

        Files.delete(tracks.resolve("first.ogg"));
        library.scanIncremental();
        assertEquals(1, library.indexedTracks().size());
        assertTrue(library.findTrack("first").isEmpty());
        assertTrue(library.findTrack("second").isPresent());
        library.close();
    }

    @Test
    @DisplayName("Properties sidecars migrate once into the JSON index and are not deleted")
    void propertiesSidecarsMigrateOnce() throws IOException {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("forest-rain.ogg"), 95_000L);
        Path sidecar = tracks.resolve("forest-rain.properties");
        Files.writeString(sidecar, """
                id=forest-rain
                biomeCategory=forest
                weather=rain
                timeOfDay=night
                dimension=overworld
                underground=true
                currentActivity=mining
                nearbyStructure=mineshaft
                inCombat=false
                nearBoss=true
                generated=false
                durationMillis=95000
                """, StandardCharsets.UTF_8);

        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        var track = library.findTrack("forest-rain").orElseThrow();
        assertEquals("forest", track.tags().biomeId());
        assertEquals("rain", track.tags().weather());
        assertEquals("night", track.tags().timeOfDay());
        assertEquals("overworld", track.tags().dimension());
        assertTrue(track.tags().underground());
        assertEquals("mining", track.tags().activity());
        assertEquals("mineshaft", track.tags().structureId());
        assertTrue(track.tags().nearBoss());
        assertTrue(track.local());
        assertTrue(Files.isRegularFile(sidecar));

        Files.writeString(sidecar, "id=forest-rain\nbiomeCategory=desert\n", StandardCharsets.UTF_8);
        library.scanNow();
        assertEquals("forest", library.findTrack("forest-rain").orElseThrow().tags().biomeId());
        assertTrue(Files.isRegularFile(sidecar));
        library.close();
    }

    @Test
    @DisplayName("Corrupt index JSON is rebuilt from files")
    void corruptIndexIsRebuilt() throws IOException {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("rebuild.ogg"), 50_000L);
        Files.writeString(tracks.resolve(TrackIndex.INDEX_FILE_NAME), "{not-json", StandardCharsets.UTF_8);

        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        assertEquals(1, library.indexedTracks().size());
        String rewritten = Files.readString(tracks.resolve(TrackIndex.INDEX_FILE_NAME), StandardCharsets.UTF_8);
        assertTrue(rewritten.contains("schemaVersion"));
        library.close();
    }

    @Test
    @DisplayName("Empty library builds an empty index without errors")
    void emptyLibraryIsEmpty() throws IOException {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();
        assertTrue(library.indexedTracks().isEmpty());
        library.close();
    }

    @Test
    @DisplayName("Read-only tracks directory keeps the index in memory")
    void readOnlyDirectoryKeepsIndexInMemory() throws IOException {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("memory.ogg"), 50_000L);
        Files.setPosixFilePermissions(tracks, Set.of(
                java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE));
        try {
            LocalTrackLibrary library = newLibrary(tracks);
            library.scanNow();
            assertEquals(1, library.indexedTracks().size());
            assertFalse(Files.exists(tracks.resolve(TrackIndex.INDEX_FILE_NAME)));
            library.close();
        } finally {
            Files.setPosixFilePermissions(tracks, Set.of(
                    java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                    java.nio.file.attribute.PosixFilePermission.OWNER_WRITE,
                    java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE));
        }
    }

    private static LocalTrackLibrary newLibrary(Path tracks) {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        return new LocalTrackLibrary(tracks, 500L * 1024L * 1024L, clock, false);
    }

    private static TrackRequest request() {
        ContextFingerprint context = new ContextFingerprint(
                "overworld", "minecraft:plains", Set.of(), false, "day", "clear", "exploring",
                false, false, null);
        return new TrackRequest(context, TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static Map<String, FileSnapshot> snapshot(Path directory) throws Exception {
        Map<String, FileSnapshot> files = new LinkedHashMap<>();
        try (Stream<Path> walk = Files.walk(directory)) {
            for (Path path : walk.filter(Files::isRegularFile).toList()) {
                FileTime modified = Files.getLastModifiedTime(path);
                files.put(directory.relativize(path).toString(), new FileSnapshot(
                        Files.size(path),
                        modified.toMillis(),
                        sha256(path)));
            }
        }
        return files;
    }

    private static String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(Files.readAllBytes(path));
        return HexFormat.of().formatHex(digest.digest());
    }

    private record FileSnapshot(long sizeBytes, long modifiedMillis, String sha256) {
    }
}
