package com.kerkfleet.aimbientmusic.foundation.infrastructure;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Localhost contract tests for {@link HttpServerConnector}.
 *
 * These tests never open a socket except to {@code 127.0.0.1}.
 *
 * @author KerkFleet
 */
class HttpServerConnectorTest {

    private static final byte[] AUDIO = new byte[] {'R', 'I', 'F', 'F', 1, 2, 3, 4};
    private static final String API_KEY = "test-key";

    private HttpServer server;
    private ExecutorService executor;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> apiKeyHeader = new AtomicReference<>();
    private final AtomicReference<String> contentType = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("Posts context JSON to the configured localhost URL and returns the audio body")
    void postsContextAndReturnsAudio() throws Exception {
        String base = startServer(200, AUDIO);
        IGameContext context = plainsContext();
        HttpServerConnector connector = new HttpServerConnector(base + "/generate", API_KEY, 5);

        CompletableFuture<byte[]> future = assertDoesNotThrow(() -> connector.generateTrack(context, 99));
        byte[] audio = future.join();

        assertArrayEquals(AUDIO, audio);
        assertEquals(1, requests.get());
        assertEquals("POST", method.get());
        assertEquals("/generate", path.get());
        assertEquals("application/json", contentType.get());
        assertEquals("Bearer " + API_KEY, authorization.get());
        assertEquals(API_KEY, apiKeyHeader.get());
        assertFalse(path.get().contains(API_KEY));
        assertEquals(expectedContextJson(HttpServerConnector.MAX_TRACK_SECONDS), body.get());
        assertEquals(HttpServerConnector.MAX_TRACK_SECONDS, connector.getMaxTrackDuration());
        connector.close();
    }

    @Test
    @DisplayName("Keeps a configured path and does not invent a generate route")
    void keepsConfiguredPath() {
        assertEquals(
                "http://127.0.0.1:8080/custom/audio",
                HttpServerConnector.parseEndpoint("http://127.0.0.1:8080/custom/audio").toString());
        assertEquals(
                "https://api.aimbient-music.com",
                HttpServerConnector.parseEndpoint("https://api.aimbient-music.com").toString());
        assertEquals(null, HttpServerConnector.parseEndpoint(""));
        assertEquals(null, HttpServerConnector.parseEndpoint("file:///tmp/audio.bin"));
    }

    @Test
    @DisplayName("Writes the context fields from the algorithm into one JSON object")
    void writesContextJson() {
        assertEquals(expectedContextJson(30), HttpServerConnector.requestJson(plainsContext(), 30));
        assertEquals("{\"durationSeconds\":4,\"context\":null}", HttpServerConnector.requestJson(null, 4));
        IGameContext quoted = mock(IGameContext.class);
        when(quoted.getWeather()).thenReturn("say \"hi\"\\");
        String json = HttpServerConnector.requestJson(quoted, 2);
        assertTrue(json.contains("\"weather\":\"say \\\"hi\\\"\\\\\""));
    }

    @Test
    @DisplayName("Does not call the server when the key or URL is missing")
    void skipsTheServerWhenUnconfigured() throws Exception {
        String base = startServer(200, AUDIO);
        HttpServerConnector missingKey = new HttpServerConnector(base + "/generate", "  ", 2);
        CompletableFuture<byte[]> noKey = assertDoesNotThrow(() -> missingKey.generateTrack(plainsContext(), 5));
        CompletionException keyError = assertThrows(CompletionException.class, noKey::join);
        assertTrue(keyError.getCause().getMessage().contains("API key"));

        HttpServerConnector missingUrl = new HttpServerConnector("  ", API_KEY, 2);
        CompletableFuture<byte[]> noUrl = assertDoesNotThrow(() -> missingUrl.generateTrack(null, 5));
        CompletionException urlError = assertThrows(CompletionException.class, noUrl::join);
        assertTrue(urlError.getCause().getMessage().contains("URL"));
        assertEquals(0, requests.get());
        assertFalse(missingKey.isServerAvailable().join());
        missingKey.close();
        missingUrl.close();
    }

    @Test
    @DisplayName("Fails the future on HTTP errors, empty audio, and a refused localhost port")
    void failsClosedOnHttpAndConnectionErrors() throws Exception {
        String base = startServer(500, new byte[0]);
        HttpServerConnector connector = new HttpServerConnector(base + "/generate", API_KEY, 2);
        CompletableFuture<byte[]> httpError = assertDoesNotThrow(() -> connector.generateTrack(null, 0));
        CompletionException statusError = assertThrows(CompletionException.class, httpError::join);
        assertTrue(statusError.getCause().getMessage().contains("HTTP 500"));
        assertEquals(1, requests.get());

        stopServer();
        requests.set(0);
        String emptyBase = startServer(200, new byte[0]);
        HttpServerConnector emptyBody = new HttpServerConnector(emptyBase + "/generate", API_KEY, 2);
        CompletionException emptyError = assertThrows(
                CompletionException.class,
                () -> emptyBody.generateTrack(null, 1).join());
        assertTrue(emptyError.getCause().getMessage().contains("empty"));

        int closedPort = closedLocalPort();
        HttpServerConnector refused = new HttpServerConnector(
                "http://127.0.0.1:" + closedPort + "/generate", API_KEY, 1);
        CompletionException refusedError = assertThrows(
                CompletionException.class,
                () -> refused.generateTrack(null, 1).join());
        assertTrue(refusedError.getCause().getMessage().contains("Generation request failed"));
        connector.close();
        emptyBody.close();
        refused.close();
    }

    @Test
    @DisplayName("Cancels an in-flight localhost generation without waiting for the body")
    void cancelsInFlightGeneration() throws Exception {
        stopServer();
        requests.set(0);
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.createContext("/generate", exchange -> {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            try {
                Thread.sleep(60_000L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(200, AUDIO.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(AUDIO);
            }
        });
        server.start();
        HttpServerConnector connector = new HttpServerConnector(
                "http://127.0.0.1:" + server.getAddress().getPort() + "/generate", API_KEY, 30);

        CompletableFuture<byte[]> future = connector.generateTrack(null, 5);
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertTrue(connector.cancelGeneration("session-end").join());
            CancellationException cancelled = assertThrows(CancellationException.class, future::join);
            assertEquals("Generation cancelled", cancelled.getMessage());
        });
        connector.close();
    }

    @Test
    @DisplayName("Does not follow a redirect and does not probe the server for status")
    void doesNotFollowRedirectsOrProbeForStatus() throws Exception {
        String base = startServer(302, AUDIO);
        HttpServerConnector connector = new HttpServerConnector(base + "/generate", API_KEY, 2);
        assertTrue(connector.isServerAvailable().join());
        assertNotNull(connector.getServerStatus().join());
        assertFalse(connector.cancelGeneration("req-1").join());
        assertEquals(0, requests.get());

        CompletionException error = assertThrows(
                CompletionException.class,
                () -> connector.generateTrack(null, 3).join());
        assertTrue(error.getCause().getMessage().contains("HTTP 302"));
        assertEquals(1, requests.get());
        assertEquals("/generate", path.get());
        connector.close();
        assertFalse(connector.isServerAvailable().join());
    }

    @Test
    @DisplayName("Fails without a request when context cannot be read")
    void failsWhenContextCannotBeRead() throws Exception {
        startServer(200, AUDIO);
        IGameContext context = mock(IGameContext.class);
        when(context.getBiomeCategory()).thenThrow(new IllegalStateException("context broken"));
        HttpServerConnector connector = new HttpServerConnector(
                "http://127.0.0.1:" + server.getAddress().getPort() + "/generate", API_KEY, 2);

        CompletableFuture<byte[]> future = assertDoesNotThrow(() -> connector.generateTrack(context, 5));
        CompletionException error = assertThrows(CompletionException.class, future::join);
        assertTrue(error.getCause().getMessage().contains("build generation request"));
        assertEquals(0, requests.get());
        connector.close();
    }

    private String startServer(int status, byte[] responseBody) throws IOException {
        stopServer();
        requests.set(0);
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.createContext("/", exchange -> handle(exchange, status, responseBody));
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private void handle(HttpExchange exchange, int status, byte[] responseBody) throws IOException {
        requests.incrementAndGet();
        method.set(exchange.getRequestMethod());
        path.set(exchange.getRequestURI().getPath());
        authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        apiKeyHeader.set(exchange.getRequestHeaders().getFirst("X-API-Key"));
        contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
        body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        exchange.getResponseHeaders().add("Content-Type", "application/octet-stream");
        if (status == 302) {
            exchange.getResponseHeaders().add("Location", "http://127.0.0.1:1/should-not-follow");
        }
        byte[] payload = responseBody == null ? new byte[0] : responseBody;
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(payload);
        }
    }

    private static int closedLocalPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            return socket.getLocalPort();
        }
    }

    private static IGameContext plainsContext() {
        IGameContext context = mock(IGameContext.class);
        when(context.getBiomeCategory()).thenReturn(BiomeCategory.PLAINS);
        when(context.getWeather()).thenReturn("clear");
        when(context.getTimeOfDay()).thenReturn("day");
        when(context.getDimension()).thenReturn("overworld");
        when(context.isUnderground()).thenReturn(false);
        when(context.getCurrentActivity()).thenReturn("exploring");
        when(context.getHeightBand()).thenReturn("surface");
        when(context.getNearbyStructure()).thenReturn(null);
        when(context.isInCombat()).thenReturn(false);
        when(context.isNearBoss()).thenReturn(false);
        when(context.getHealthLevel()).thenReturn("high");
        when(context.getNearbyMobCount()).thenReturn(0);
        when(context.getLightLevel()).thenReturn(15);
        when(context.getEquipment()).thenReturn("exploration");
        when(context.isMounted()).thenReturn(false);
        return context;
    }

    private static String expectedContextJson(int durationSeconds) {
        return "{\"durationSeconds\":" + durationSeconds + ",\"context\":{"
                + "\"biome\":\"plains\","
                + "\"weather\":\"clear\","
                + "\"timeOfDay\":\"day\","
                + "\"dimension\":\"overworld\","
                + "\"underground\":false,"
                + "\"activity\":\"exploring\","
                + "\"heightBand\":\"surface\","
                + "\"structure\":null,"
                + "\"combat\":false,"
                + "\"boss\":false,"
                + "\"healthLevel\":\"high\","
                + "\"nearbyMobCount\":0,"
                + "\"lightLevel\":15,"
                + "\"equipment\":\"exploration\","
                + "\"mounted\":false}}";
    }
}
