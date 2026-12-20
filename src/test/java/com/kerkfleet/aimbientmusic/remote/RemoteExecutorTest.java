package com.kerkfleet.aimbientmusic.remote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Remote executor threading, cancel, timeout, and monotonic backoff (Spec DW-18).
 */
class RemoteExecutorTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("HTTP runs on the remote executor, never the caller thread")
    void httpRunsOnRemoteExecutor() throws Exception {
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            server.slow("/catalog.json", 400L, "{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
            RemoteHttpTransport transport = shortTimeoutTransport();
            try {
                long started = System.nanoTime();
                CompletableFuture<RemoteResponse> future = transport.send(
                        RemoteRequest.catalog(URI.create(server.url("/catalog.json"))));
                long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                assertTrue(elapsedMs < 250L, "send() blocked the caller thread");
                assertFalse(future.isDone());
                RemoteResponse response = future.orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(200, response.statusCode());
                assertEquals("{\"ok\":true}", new String(response.body(), StandardCharsets.UTF_8));
                assertNotEquals(0, server.requests.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Request timeout is enforced against a slow localhost server")
    void requestTimeoutIsEnforced() throws Exception {
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            server.slow("/slow", 5_000L, new byte[] {1, 2, 3});
            RemoteHttpTransport transport = new RemoteHttpTransport(
                    new RemoteExecutor(),
                    Duration.ofSeconds(1),
                    Duration.ofMillis(400),
                    Duration.ofSeconds(2));
            try {
                CompletableFuture<RemoteResponse> future = transport.send(
                        RemoteRequest.get(URI.create(server.url("/slow")), 1024));
                CompletionException error = assertThrows(CompletionException.class,
                        () -> future.orTimeout(5, TimeUnit.SECONDS).join());
                String message = error.getCause().getMessage();
                assertTrue(message.contains("Remote request failed")
                        || AsciiText.lower(message).contains("timed"));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Session end cancels in-flight work and terminates executor threads")
    void sessionEndCancelsAndStopsExecutor() throws Exception {
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            server.hang("/hang");
            RemoteExecutor executor = new RemoteExecutor();
            RemoteHttpTransport transport = new RemoteHttpTransport(
                    executor,
                    Duration.ofSeconds(1),
                    Duration.ofSeconds(15),
                    Duration.ofSeconds(15));
            CompletableFuture<RemoteResponse> future = transport.send(
                    RemoteRequest.get(URI.create(server.url("/hang")), 1024));
            Thread.sleep(100L);
            transport.endSession();
            assertThrows(CancellationException.class, () -> future.join());
            assertTrue(executor.isShutdown());
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!executor.isTerminated() && System.nanoTime() < deadline) {
                Thread.sleep(20L);
            }
            assertTrue(executor.isTerminated());
        }
    }

    @Test
    @DisplayName("Download writes through a .part file on the remote executor")
    void downloadUsesPartFileOffCallerThread() throws Exception {
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            byte[] audio = new byte[] {'O', 'g', 'g', 'S', 1, 2, 3};
            server.bytes("/track.ogg", 200, audio);
            RemoteHttpTransport transport = shortTimeoutTransport();
            try {
                Path destination = tempDir.resolve("track.ogg");
                String sha = RemoteHttpTransport.sha256Hex(audio);
                RemoteDownload download = transport.download(
                        RemoteRequest.audio(URI.create(server.url("/track.ogg")), sha),
                        destination)
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertEquals(destination, download.file());
                assertTrue(Files.isRegularFile(destination));
                assertFalse(Files.exists(tempDir.resolve("track.ogg.part")));
                assertEquals(sha, download.sha256());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Backoff uses monotonic elapsed time and caps at 15 minutes")
    void backoffUsesMonotonicTime() {
        AtomicLong nanos = new AtomicLong();
        RemoteBackoff backoff = new RemoteBackoff(nanos::get);
        assertTrue(backoff.isReady());
        backoff.recordFailure();
        assertEquals(RemoteBackoff.INITIAL_DELAY_MS, backoff.currentDelayMs());
        nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(RemoteBackoff.INITIAL_DELAY_MS - 1));
        assertFalse(backoff.isReady());
        nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(1));
        assertTrue(backoff.isReady());
        backoff.recordFailure();
        assertEquals(RemoteBackoff.INITIAL_DELAY_MS * 2, backoff.currentDelayMs());
        for (int i = 0; i < 12; i++) {
            backoff.recordFailure();
        }
        assertEquals(RemoteBackoff.MAX_DELAY_MS, backoff.currentDelayMs());
        backoff.reset();
        assertTrue(backoff.isReady());
        assertEquals(0L, backoff.currentDelayMs());
    }

    @Test
    @DisplayName("Download backoff caps at 10 minutes")
    void downloadBackoffCapsAtTenMinutes() {
        AtomicLong nanos = new AtomicLong();
        RemoteBackoff backoff = new RemoteBackoff(nanos::get, RemoteBackoff.DOWNLOAD_MAX_DELAY_MS);
        for (int i = 0; i < 12; i++) {
            backoff.recordFailure();
        }
        assertEquals(RemoteBackoff.DOWNLOAD_MAX_DELAY_MS, backoff.currentDelayMs());
    }

    private static RemoteHttpTransport shortTimeoutTransport() {
        return new RemoteHttpTransport(
                new RemoteExecutor(),
                Duration.ofSeconds(2),
                Duration.ofSeconds(5),
                Duration.ofSeconds(5));
    }
}
