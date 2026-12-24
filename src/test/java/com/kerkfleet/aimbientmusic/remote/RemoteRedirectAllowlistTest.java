package com.kerkfleet.aimbientmusic.remote;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
 * HTTP 302 targets are checked against the same host allowlist as downloads.
 */
class RemoteRedirectAllowlistTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("HTTP 302 to an allowlisted loopback host is followed")
    void allowlistedRedirectIsFollowed() throws Exception {
        byte[] body = "ogg-bytes".getBytes(StandardCharsets.UTF_8);
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            server.redirect("/from", server.url("/to"));
            server.bytes("/to", 200, body);
            RemoteHttpTransport transport = transport();
            try {
                RemoteResponse response = transport.send(RemoteRequest.get(
                        URI.create(server.url("/from")), 1024))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertEquals(200, response.statusCode());
                assertArrayEquals(body, response.body());
                assertEquals(2, server.requests.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("HTTP 302 to an off-allowlist host is rejected without following it")
    void offAllowlistRedirectIsRejected() throws Exception {
        try (LocalHttpFixture server = LocalHttpFixture.start();
                LocalHttpFixture other = LocalHttpFixture.start()) {
            other.bytes("/stolen", 200, "nope".getBytes(StandardCharsets.UTF_8));
            server.redirect("/from", "https://evil.example/stolen");
            RemoteHttpTransport transport = transport();
            try {
                CompletionException error = assertThrows(CompletionException.class, () -> transport.send(
                        RemoteRequest.get(URI.create(server.url("/from")), 1024))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join());
                assertTrue(error.getCause().getMessage().contains("redirect target is not allowed"));
                assertEquals(1, server.requests.get());
                assertEquals(0, other.requests.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Cross-host 302 from the API host to the CDN strips Authorization")
    void crossHostRedirectStripsAuthorization() throws Exception {
        byte[] body = "ogg-bytes".getBytes(StandardCharsets.UTF_8);
        try (LocalHttpFixture api = LocalHttpFixture.start();
                LocalHttpFixture cdn = LocalHttpFixture.startOn("localhost")) {
            api.redirect("/v1/audio/pass-0001", cdn.url("/pass-0001.ogg"));
            cdn.bytes("/pass-0001.ogg", 200, body);
            RemoteHttpTransport transport = transport();
            try {
                RemoteResponse response = transport.send(RemoteRequest.audio(
                                URI.create(api.url("/v1/audio/pass-0001")), null)
                        .withBearerToken("library-pass-test-token"))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertEquals(200, response.statusCode());
                assertArrayEquals(body, response.body());
                assertEquals("Bearer library-pass-test-token", api.lastAuthorization.get());
                assertNull(cdn.lastAuthorization.get());
                assertEquals(1, api.requests.get());
                assertEquals(1, cdn.requests.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Download follows an allowlisted 302 and rejects an off-allowlist 302")
    void downloadHonorsRedirectAllowlist() throws Exception {
        byte[] body = "track".getBytes(StandardCharsets.UTF_8);
        Path allowed = tempDir.resolve("allowed.ogg");
        Path blocked = tempDir.resolve("blocked.ogg");
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            server.redirect("/ok", server.url("/audio"));
            server.bytes("/audio", 200, body);
            server.redirect("/bad", "https://evil.example/audio");
            RemoteHttpTransport transport = transport();
            try {
                RemoteDownload download = transport.download(
                        RemoteRequest.audio(URI.create(server.url("/ok")), null), allowed)
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertEquals(allowed, download.file());
                assertArrayEquals(body, Files.readAllBytes(allowed));

                CompletionException error = assertThrows(CompletionException.class, () -> transport.download(
                        RemoteRequest.audio(URI.create(server.url("/bad")), null), blocked)
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join());
                assertTrue(error.getCause().getMessage().contains("redirect target is not allowed"));
                assertTrue(Files.notExists(blocked));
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
