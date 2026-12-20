package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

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
    @DisplayName("Read-only tracks directory logs one WARN and does not crash")
    void readOnlyTracksDirectoryWarnsOnce() throws Exception {
        Path tracksFile = tempDir.resolve("tracks");
        Files.writeString(tracksFile, "not-a-directory", StandardCharsets.UTF_8);
        HostedTrackStore store = new HostedTrackStore(tracksFile);
        try (LogCapture logs = LogCapture.attach(HostedTrackStore.class)) {
            assertFalse(store.writable());
            assertFalse(store.writable());
            assertEquals(1L, logs.warnCount());
        }
    }
}
