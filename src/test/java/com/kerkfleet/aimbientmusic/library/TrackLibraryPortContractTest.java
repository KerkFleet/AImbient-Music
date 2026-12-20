package com.kerkfleet.aimbientmusic.library;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;

/**
 * Spec 2 DW-13 library half: LocalTrackLibrary implements TrackLibraryPort.
 */
class TrackLibraryPortContractTest {

    private static final long SEED = 13_013L;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("LocalTrackLibrary implements TrackLibraryPort exactly")
    void localTrackLibraryImplementsPort() {
        assertTrue(TrackLibraryPort.class.isAssignableFrom(LocalTrackLibrary.class));
        LocalTrackLibrary library = newLibrary(tempDir.resolve("tracks"));
        TrackLibraryPort port = library;
        assertInstanceOf(TrackLibraryPort.class, port);
        library.close();
    }

    @Test
    @DisplayName("Empty library select returns empty and does not throw")
    void emptyLibraryReturnsEmpty() throws Exception {
        Path tracks = tempDir.resolve("empty");
        Files.createDirectories(tracks);
        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        Optional<LibraryTrack> selected = library.select(ambientRequest());

        assertTrue(selected.isEmpty());
        assertTrue(library.lastSelectionRung().isEmpty());
        library.recordPlayed("missing");
        library.markUnplayable("missing");
        library.close();
    }

    @Test
    @DisplayName("select returns an indexed track and recordPlayed updates recency")
    void selectAndRecordPlayedUseIndexedTracks() throws Exception {
        Path tracks = tempDir.resolve("playable");
        Files.createDirectories(tracks);
        writeTagged(tracks, "forest.ogg", "minecraft:forest", "forest");
        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        LibraryTrack selected = library.select(ambientRequest()).orElseThrow();
        assertEquals("forest", selected.id());
        assertEquals(1, library.lastSelectionRung().orElseThrow());
        library.recordPlayed(selected.id());
        assertEquals(1, library.recencyHistory().size());
        assertEquals("forest", library.recencyHistory().get(0));
        library.close();
    }

    @Test
    @DisplayName("markUnplayable drops a track from candidates for the session")
    void markUnplayableRemovesTrackForSession() throws Exception {
        Path tracks = tempDir.resolve("unplayable");
        Files.createDirectories(tracks);
        writeTagged(tracks, "keep.ogg", "minecraft:forest", "forest");
        writeTagged(tracks, "drop.ogg", "minecraft:forest", "forest");
        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        library.markUnplayable("drop");
        for (int i = 0; i < 20; i++) {
            LibraryTrack selected = library.select(ambientRequest()).orElseThrow();
            assertEquals("keep", selected.id());
        }
        assertTrue(library.indexedTracks().stream().noneMatch(track -> "drop".equals(track.id())));
        library.close();
    }

    @Test
    @DisplayName("Untagged imported tracks are selectable as general ambient")
    void untaggedImportedTracksAreSelectable() throws Exception {
        Path tracks = tempDir.resolve("untagged");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("drop-in.ogg"), 100_000L);
        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        LibraryTrack selected = library.select(ambientRequest()).orElseThrow();
        assertEquals("drop-in", selected.id());
        library.close();
    }

    @Test
    @DisplayName("LocalTrackLibrary select uses TrackSelector against the in-memory index")
    void selectUsesTrackSelector() throws Exception {
        Path tracks = tempDir.resolve("selector");
        Files.createDirectories(tracks);
        writeTagged(tracks, "forest.ogg", "minecraft:forest", "forest");
        LocalTrackLibrary library = newLibrary(tracks);
        library.scanNow();

        assertEquals(
                com.kerkfleet.aimbientmusic.library.select.TrackSelector.DEFAULT_TOP_K,
                library.selector().topK());
        LibraryTrack selected = library.select(ambientRequest()).orElseThrow();
        assertEquals("forest", selected.id());
        library.close();
    }

    @Test
    @DisplayName("library select path stays free of Minecraft, Forge, Mojang, and LWJGL")
    void libraryStaysPureJava() {
        JavaClasses classes = new ClassFileImporter()
                .importPackages("com.kerkfleet.aimbientmusic.library");

        noClasses()
                .should().dependOnClassesThat().resideInAnyPackage(
                        "net.minecraft..",
                        "net.minecraftforge..",
                        "com.mojang..",
                        "org.lwjgl..")
                .because("library/** including the selector must stay pure Java")
                .check(classes);
    }

    private LocalTrackLibrary newLibrary(Path tracks) {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        return new LocalTrackLibrary(
                tracks, 500L * 1024L * 1024L, clock, false, new Random(SEED));
    }

    private static TrackRequest ambientRequest() {
        ContextFingerprint context = new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
        return new TrackRequest(context, TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static void writeTagged(Path tracks, String fileName, String biomeId, String biomeTag)
            throws Exception {
        SyntheticOgg.write(tracks.resolve(fileName), 100_000L);
        String base = fileName.substring(0, fileName.length() - 4);
        Files.writeString(tracks.resolve(base + ".json"), """
                {
                  "dimension": "overworld",
                  "biomeId": "%s",
                  "biomeTags": ["%s"],
                  "underground": false,
                  "timeOfDay": "day",
                  "weather": "clear",
                  "activity": "exploring",
                  "inCombat": false,
                  "nearBoss": false,
                  "structureId": null
                }
                """.formatted(biomeId, biomeTag), StandardCharsets.UTF_8);
    }
}
