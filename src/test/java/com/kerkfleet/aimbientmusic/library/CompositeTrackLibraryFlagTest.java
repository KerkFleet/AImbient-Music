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
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTier;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.contract.v1.ContextFingerprintV1;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.FlaggedTrackIndex;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Flag exclusion in {@link CompositeTrackLibrary}: id, sha256 across lanes,
 * and other tracks in the same context stay selectable.
 */
class CompositeTrackLibraryFlagTest {

    private static final long SEED = 24_024L;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Flagged id is skipped; another track in the same context stays selectable")
    void flaggedIdExcludedAndSiblingRemains() throws Exception {
        Harness harness = Harness.open(tempDir);
        try {
            writeTagged(harness.tracks, "forest-a.ogg", 100_000L, 11, "minecraft:forest", "forest");
            writeTagged(harness.tracks, "forest-b.ogg", 100_000L, 22, "minecraft:forest", "forest");
            harness.local.scanNow();
            harness.library.start();
            FlaggedTrackIndex flags = new FlaggedTrackIndex();
            flags.flag("forest-a", harness.library.sha256Of("forest-a").orElse(""));
            harness.library.setFlaggedTracks(flags);

            for (int i = 0; i < 12; i++) {
                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("forest-b", selected.id());
            }
            assertFalse(harness.library.lastSelectAllMatchingFlagged());
            assertTrue(harness.library.hasOnDiskPlayable());
        } finally {
            harness.close();
        }
    }

    @Test
    @DisplayName("Same sha256 in tracks/ and cache/free-pack/ is excluded in both lanes")
    void sha256MatchExcludesTracksAndFreePackCopies() throws Exception {
        byte[] audio = SyntheticOgg.bytes(100_000L, 64);
        String sha = CacheTestSupport.sha256Hex(audio);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/same.ogg", 200, audio);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                Files.write(harness.tracks.resolve("unzipped-pack.ogg"), audio);
                writeSidecar(harness.tracks, "unzipped-pack", "minecraft:forest", "forest");
                writeTagged(harness.tracks, "forest-keep.ogg", 100_000L, 33, "minecraft:forest", "forest");
                harness.local.scanNow();
                harness.library.start();
                CatalogTrackV1 cached = entry("free-same-bytes", server.url("/same.ogg"), audio, sha);
                CacheTestSupport.join(harness.freePack.download(cached, harness.transport));

                FlaggedTrackIndex flags = new FlaggedTrackIndex();
                flags.flag("unzipped-pack", sha);
                harness.library.setFlaggedTracks(flags);

                for (int i = 0; i < 12; i++) {
                    LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                    assertEquals("forest-keep", selected.id());
                }
                assertTrue(harness.freePack.findBySha256(sha).isPresent());
                assertTrue(Files.isRegularFile(harness.tracks.resolve("unzipped-pack.ogg")));
                assertTrue(harness.library.hasOnDiskPlayable());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("When every matching track is flagged, select is empty and reports all flagged")
    void allMatchingFlaggedReportsQuietSelection() throws Exception {
        Harness harness = Harness.open(tempDir);
        try {
            writeTagged(harness.tracks, "forest-a.ogg", 100_000L, 11, "minecraft:forest", "forest");
            writeTagged(harness.tracks, "forest-b.ogg", 100_000L, 22, "minecraft:forest", "forest");
            harness.local.scanNow();
            harness.library.start();
            FlaggedTrackIndex flags = new FlaggedTrackIndex();
            flags.flag("forest-a", "");
            flags.flag("forest-b", "");
            harness.library.setFlaggedTracks(flags);

            Optional<LibraryTrack> selected = harness.library.select(mediumForest());
            assertTrue(selected.isEmpty());
            assertTrue(harness.library.lastSelectAllMatchingFlagged());
            assertTrue(harness.library.hasOnDiskPlayable());
        } finally {
            harness.close();
        }
    }

    @Test
    @DisplayName("Removing a flag restores the track")
    void removingFlagRestoresTrack() throws Exception {
        Harness harness = Harness.open(tempDir);
        try {
            writeTagged(harness.tracks, "forest-a.ogg", 100_000L, 11, "minecraft:forest", "forest");
            harness.local.scanNow();
            harness.library.start();
            FlaggedTrackIndex flags = new FlaggedTrackIndex();
            flags.flag("forest-a", "");
            harness.library.setFlaggedTracks(flags);
            assertTrue(harness.library.select(mediumForest()).isEmpty());

            harness.library.setFlaggedTracks(new FlaggedTrackIndex());
            assertEquals("forest-a", harness.library.select(mediumForest()).orElseThrow().id());
        } finally {
            harness.close();
        }
    }

    private static TrackRequest mediumForest() {
        return new TrackRequest(forestContext(), TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static ContextFingerprint forestContext() {
        return new ContextFingerprint(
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
    }

    private static CatalogTrackV1 entry(String id, String url, byte[] audio, String sha) {
        return new CatalogTrackV1(
                id,
                CatalogTier.FREE_PACK,
                url,
                sha,
                100.0d,
                TrackLengthBucket.MEDIUM,
                false,
                new ContextFingerprintV1(
                        1, "overworld", "minecraft:forest", java.util.List.of("forest"),
                        false, "day", "clear", "exploring", false, false, null),
                "aimbient-generated");
    }

    private static void writeTagged(
            Path tracks, String fileName, long durationMillis, int padding, String biomeId, String biomeTag)
            throws Exception {
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve(fileName), durationMillis, padding);
        String base = fileName.substring(0, fileName.length() - 4);
        writeSidecar(tracks, base, biomeId, biomeTag);
    }

    private static void writeSidecar(Path tracks, String base, String biomeId, String biomeTag)
            throws Exception {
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

    private static final class Harness implements AutoCloseable {
        final Path tracks;
        final LocalTrackLibrary local;
        final RemoteHttpTransport transport;
        final FreePackTrackCache freePack;
        final SessionTrackCache session;
        final CompositeTrackLibrary library;

        private Harness(
                Path tracks,
                LocalTrackLibrary local,
                RemoteHttpTransport transport,
                FreePackTrackCache freePack,
                SessionTrackCache session,
                CompositeTrackLibrary library) {
            this.tracks = tracks;
            this.local = local;
            this.transport = transport;
            this.freePack = freePack;
            this.session = session;
            this.library = library;
        }

        static Harness open(Path configDir) throws Exception {
            Path root = configDir.resolve("aimbient-music");
            Path tracks = root.resolve("tracks");
            Files.createDirectories(tracks);
            Clock clock = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC);
            LocalTrackLibrary local = new LocalTrackLibrary(
                    tracks, 500L * 1024L * 1024L, clock, false, new Random(SEED));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FreePackTrackCache freePack = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(configDir), 250, clock);
            SessionTrackCache session = new SessionTrackCache(
                    SessionTrackCache.cacheDirectory(configDir), 200, clock);
            CompositeTrackLibrary library = new CompositeTrackLibrary(
                    local, freePack, session, transport, new Random(SEED));
            return new Harness(tracks, local, transport, freePack, session, library);
        }

        @Override
        public void close() {
            session.endSession();
            freePack.endSession();
            local.close();
            transport.close();
        }
    }
}
