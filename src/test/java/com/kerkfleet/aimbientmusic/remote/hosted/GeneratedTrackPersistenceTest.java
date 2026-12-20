package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.library.SyntheticWav;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityGenerationPort;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityHttpFixture;

/**
 * Spec DW-9 hosted half: paid generated tracks persist in {@code tracks/} with a sidecar.
 */
class GeneratedTrackPersistenceTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Hosted paid generation writes tracks/, sidecar, local index, and survives session end")
    void hostedPaidTrackPersistsAndSelectsOffline() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            byte[] ogg = HostedTestSupport.oggBytes();
            String sha = HostedTestSupport.sha256Hex(ogg);
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 200, HostedTestSupport.generateSuccessJson(server.url("/gen-abc123.ogg"), sha));
            server.bytes("/gen-abc123.ogg", 200, ogg);

            LocalTrackLibrary library = HostedTestSupport.newLibrary(tracks);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedGenerationPort port = new HostedGenerationPort(
                    transport,
                    URI.create(server.baseUrl()),
                    HostedTestSupport.TOKEN,
                    tracks,
                    library,
                    clock,
                    clock);
            try {
                port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                port.requestAsync(HostedTestSupport.canonicalRequest(), "persist-1");
                HostedTestSupport.await(port, "persist-1");

                Path audio = tracks.resolve("gen-abc123.ogg");
                Path sidecar = tracks.resolve("gen-abc123.json");
                assertTrue(Files.isRegularFile(audio));
                assertTrue(Files.isRegularFile(sidecar));
                String sidecarJson = Files.readString(sidecar, StandardCharsets.UTF_8);
                assertTrue(sidecarJson.contains("\"biomeId\""));
                assertTrue(sidecarJson.contains("minecraft:cherry_grove"));
                assertTrue(sidecarJson.contains("\"inCombat\""));
                assertTrue(sidecarJson.contains("\"nearBoss\""));

                LibraryTrack indexed = library.findTrack("gen-abc123").orElseThrow();
                assertTrue(indexed.local());
                assertEquals("minecraft:cherry_grove", indexed.tags().biomeId());
                library.endSession();
            } finally {
                port.close();
                library.close();
                transport.close();
            }
        }

        LocalTrackLibrary restarted = new LocalTrackLibrary(tracks);
        restarted.scanNow();
        try {
            LibraryTrack persisted = restarted.findTrack("gen-abc123").orElseThrow();
            assertTrue(persisted.local());
            assertTrue(Files.isRegularFile(persisted.file()));
            TrackRequest request = HostedTestSupport.canonicalRequest();
            Optional<LibraryTrack> selected = restarted.select(request);
            assertTrue(selected.isPresent());
            assertEquals("gen-abc123", selected.get().id());
        } finally {
            restarted.close();
        }
    }

    @Test
    @DisplayName("BYOK generation writes tracks/ WAV, sidecar, local index, and survives session end")
    void byokTrackPersistsAndSelectsOffline() throws Exception {
        Path tracks = tempDir.resolve("byok-tracks");
        Files.createDirectories(tracks);
        Path freePack = tempDir.resolve("cache/free-pack");
        Path session = tempDir.resolve("cache/session");
        Files.createDirectories(freePack);
        Files.createDirectories(session);
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(52_000L));
            LocalTrackLibrary library = HostedTestSupport.newLibrary(tracks);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            StabilityGenerationPort port = new StabilityGenerationPort(
                    transport,
                    URI.create(server.baseUrl()),
                    "stability-test-key-value",
                    tracks,
                    library);
            try {
                port.requestAsync(HostedTestSupport.canonicalRequest(), "byok-persist-1");
                port.await("byok-persist-1", 10, TimeUnit.SECONDS);
                Path audio;
                try (var files = Files.list(tracks)) {
                    audio = files.filter(GeneratedTrackPersistenceTest::isWav)
                            .findFirst()
                            .orElseThrow();
                }
                Path audioName = audio.getFileName();
                String id = audioName == null ? "" : audioName.toString().replace(".wav", "");
                Path sidecar = tracks.resolve(id + ".json");
                assertTrue(Files.isRegularFile(audio));
                assertTrue(Files.isRegularFile(sidecar));
                String sidecarJson = Files.readString(sidecar, StandardCharsets.UTF_8);
                assertTrue(sidecarJson.contains("\"biomeId\""));
                assertTrue(sidecarJson.contains("minecraft:cherry_grove"));
                LibraryTrack indexed = library.findTrack(id).orElseThrow();
                assertTrue(indexed.local());
                assertEquals("minecraft:cherry_grove", indexed.tags().biomeId());
                library.endSession();
            } finally {
                port.close();
                library.close();
                transport.close();
            }
        }

        LocalTrackLibrary restarted = new LocalTrackLibrary(tracks);
        restarted.scanNow();
        try {
            LibraryTrack persisted = restarted.indexedTracks().stream()
                    .filter(track -> isWav(track.file()))
                    .findFirst()
                    .orElseThrow();
            assertTrue(persisted.local());
            assertTrue(Files.isRegularFile(persisted.file()));
            Optional<LibraryTrack> selected = restarted.select(HostedTestSupport.canonicalRequest());
            assertTrue(selected.isPresent());
            assertEquals(persisted.id(), selected.get().id());
            try (var cached = Files.list(freePack)) {
                assertEquals(0L, cached.count());
            }
            try (var cached = Files.list(session)) {
                assertEquals(0L, cached.count());
            }
        } finally {
            restarted.close();
        }
    }

    @Test
    @DisplayName("Read-only tracks directory logs one WARN and does not crash")
    void readOnlyTracksDirectoryWarnsOnce() throws Exception {
        Path tracksFile = tempDir.resolve("tracks-file");
        Files.writeString(tracksFile, "not-a-directory", StandardCharsets.UTF_8);
        HostedTrackStore store = new HostedTrackStore(tracksFile);
        try (LogCapture logs = LogCapture.attach(HostedTrackStore.class)) {
            assertFalse(store.writable());
            assertFalse(store.writable());
            assertEquals(1L, logs.warnCount());
        }
    }

    @Test
    @DisplayName("Generate path on read-only tracks/ saves nothing, warns once, and does not crash")
    void generateOnReadOnlyTracksWarnsOnceAndSavesNothing() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        LocalTrackLibrary library = HostedTestSupport.newLibrary(tracks);
        Set<PosixFilePermission> original = null;
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            byte[] ogg = HostedTestSupport.oggBytes();
            String sha = HostedTestSupport.sha256Hex(ogg);
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 200, HostedTestSupport.generateSuccessJson(server.url("/gen-abc123.ogg"), sha));
            server.bytes("/gen-abc123.ogg", 200, ogg);
            original = makeReadOnly(tracks);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedGenerationPort port = new HostedGenerationPort(
                    transport,
                    URI.create(server.baseUrl()),
                    HostedTestSupport.TOKEN,
                    tracks,
                    library,
                    clock,
                    clock);
            try (LogCapture logs = LogCapture.attach(HostedTrackStore.class)) {
                port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                port.requestAsync(HostedTestSupport.canonicalRequest(), "readonly-1");
                HostedTestSupport.await(port, "readonly-1");
                assertEquals(1, server.generateRequests.get());
                assertEquals(0, server.downloadRequests.get());
                assertFalse(Files.exists(tracks.resolve("gen-abc123.ogg")));
                assertFalse(Files.exists(tracks.resolve("gen-abc123.json")));
                assertEquals(1L, logs.warnCount());
            } finally {
                port.close();
                transport.close();
            }
        } finally {
            restorePermissions(tracks, original);
            library.close();
        }
    }

    private static boolean isWav(Path path) {
        Path fileName = path.getFileName();
        return fileName != null && fileName.toString().endsWith(".wav");
    }

    private static Set<PosixFilePermission> makeReadOnly(Path directory) throws Exception {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            throw new AssertionError("POSIX permissions are required for the read-only tracks test");
        }
        Set<PosixFilePermission> original = Files.getPosixFilePermissions(directory);
        Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-xr-xr-x"));
        return original;
    }

    private static void restorePermissions(Path directory, Set<PosixFilePermission> original)
            throws Exception {
        if (original != null && Files.exists(directory)) {
            Files.setPosixFilePermissions(directory, original);
        }
    }
}
