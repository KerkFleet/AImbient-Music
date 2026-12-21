package com.kerkfleet.aimbientmusic.remote;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Size caps, gzip decode, SHA-256 mismatch, and spec timeout constants (Spec DW-18).
 */
class RemoteLimitsTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Spec timeouts and size caps match 5s/15s/120s and 5 MB / 100 MB")
    void specLimitsArePinned() {
        assertEquals(Duration.ofSeconds(5), RemoteLimits.CONNECT_TIMEOUT);
        assertEquals(Duration.ofSeconds(15), RemoteLimits.REQUEST_TIMEOUT);
        assertEquals(Duration.ofSeconds(120), RemoteLimits.GENERATION_TIMEOUT);
        assertEquals(Duration.ofSeconds(15), RemoteLimits.requestTimeout(false));
        assertEquals(Duration.ofSeconds(120), RemoteLimits.requestTimeout(true));
        assertEquals(Duration.ofSeconds(5), RemoteLimits.LLM_TIMEOUT);
        assertEquals(5 * 1024 * 1024, RemoteLimits.CATALOG_JSON_MAX_BYTES);
        assertEquals(100 * 1024 * 1024, RemoteLimits.AUDIO_MAX_BYTES);
        assertEquals(64 * 1024, RemoteLimits.LLM_JSON_MAX_BYTES);
    }

    @Test
    @DisplayName("Oversize decoded responses are aborted")
    void oversizeResponseIsAborted() throws Exception {
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            server.bytes("/huge", 200, new byte[2048]);
            RemoteHttpTransport transport = transport();
            try {
                CompletionException error = assertThrows(CompletionException.class, () -> transport.send(
                        RemoteRequest.get(URI.create(server.url("/huge")), 1024))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join());
                assertTrue(error.getCause().getMessage().contains("size cap"));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Gzip catalog JSON is decoded under the size cap")
    void gzipCatalogIsDecoded() throws Exception {
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            byte[] json = "{\"schema_version\":1}".getBytes(StandardCharsets.UTF_8);
            server.gzipJson("/catalog.json", json);
            RemoteHttpTransport transport = transport();
            try {
                RemoteResponse response = transport.send(
                        RemoteRequest.catalog(URI.create(server.url("/catalog.json"))))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertArrayEquals(json, response.body());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("SHA-256 mismatch discards the download and leaves no .part file")
    void shaMismatchDiscardsDownload() throws Exception {
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            byte[] audio = new byte[] {9, 8, 7, 6};
            server.bytes("/bad.ogg", 200, audio);
            RemoteHttpTransport transport = transport();
            try {
                Path destination = tempDir.resolve("bad.ogg");
                CompletionException error = assertThrows(CompletionException.class, () -> transport.download(
                        RemoteRequest.audio(
                                URI.create(server.url("/bad.ogg")),
                                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"),
                        destination)
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join());
                assertTrue(error.getCause().getMessage().contains("SHA-256 mismatch"));
                assertFalse(Files.exists(destination));
                assertFalse(Files.exists(tempDir.resolve("bad.ogg.part")));
            } finally {
                transport.close();
            }
        }
    }

    private static RemoteHttpTransport transport() {
        return new RemoteHttpTransport(
                new RemoteExecutor(),
                Duration.ofSeconds(2),
                Duration.ofSeconds(5),
                Duration.ofSeconds(5));
    }
}
