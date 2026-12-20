package com.kerkfleet.aimbientmusic.foundation.infrastructure;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Posts game context to a configured music server and returns the audio body.
 *
 * The post target is the server URL exactly as configured. This class does
 * not follow redirects and does not retry, so a failed call is not sent
 * again. A blank URL, a blank API key, or an HTTP failure completes the
 * future exceptionally and does not throw to the caller.
 *
 * No server is bundled with this mod. The caller supplies the URL.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class HttpServerConnector implements ServerConnector {

    private static final Logger LOGGER = LogManager.getLogger(HttpServerConnector.class);

    /**
     * Seconds requested when the audio stage asks for the connector maximum.
     * The response body is still whatever the server returns.
     */
    static final int MAX_TRACK_SECONDS = 30;

    private static final String CONNECTOR_VERSION = "http-1.1";

    private final String serverUrl;
    private final String apiKey;
    private final int timeoutSeconds;
    private final URI endpoint;
    private final HttpClient client;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicReference<InFlightGeneration> inFlight = new AtomicReference<>();

    /**
     * Creates a connector for one configured server.
     *
     * @param serverUrl      post target; blank or non-http values never open a socket
     * @param apiKey         raw key from configuration; never logged
     * @param timeoutSeconds request timeout; values below 1 become 1
     */
    public HttpServerConnector(String serverUrl, String apiKey, int timeoutSeconds) {
        this.serverUrl = serverUrl == null ? "" : serverUrl.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.timeoutSeconds = timeoutSeconds < 1 ? 1 : timeoutSeconds;
        this.endpoint = parseEndpoint(this.serverUrl);
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(this.timeoutSeconds))
                .followRedirects(HttpClient.Redirect.NEVER)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        if (endpoint == null || !headerSafe(this.apiKey)) {
            LOGGER.info("Remote generation connector will not send; URL or API key is unusable");
        } else {
            LOGGER.debug("Remote generation connector ready for {}", endpoint);
        }
    }

    /**
     * Builds the JSON body described in the release checklist.
     *
     * @param context         game context, or null
     * @param durationSeconds already clamped duration
     * @return JSON object text
     */
    static String requestJson(IGameContext context, int durationSeconds) {
        StringBuilder body = new StringBuilder();
        body.append("{\"durationSeconds\":").append(durationSeconds).append(",\"context\":");
        if (context == null) {
            body.append("null}");
            return body.toString();
        }
        body.append('{');
        JsonWriter writer = new JsonWriter(body);
        String biome = context.getBiomeCategory() == null
                ? null
                : context.getBiomeCategory().getConfigKey();
        writer.stringField("biome", biome);
        writer.stringField("weather", context.getWeather());
        writer.stringField("timeOfDay", context.getTimeOfDay());
        writer.stringField("dimension", context.getDimension());
        writer.booleanField("underground", context.isUnderground());
        writer.stringField("activity", context.getCurrentActivity());
        writer.stringField("heightBand", context.getHeightBand());
        writer.stringField("structure", context.getNearbyStructure());
        writer.booleanField("combat", context.isInCombat());
        writer.booleanField("boss", context.isNearBoss());
        writer.stringField("healthLevel", context.getHealthLevel());
        writer.numberField("nearbyMobCount", context.getNearbyMobCount());
        writer.numberField("lightLevel", context.getLightLevel());
        writer.stringField("equipment", context.getEquipment());
        writer.booleanField("mounted", context.isMounted());
        body.append("}}");
        return body.toString();
    }

    /**
     * Parses an http or https URL. Any other value yields null and no request.
     *
     * @param serverUrl candidate URL
     * @return absolute endpoint, or null when the value cannot be posted to
     */
    static URI parseEndpoint(String serverUrl) {
        if (serverUrl == null || serverUrl.isBlank() || !headerSafe(serverUrl)) {
            return null;
        }
        URI uri;
        try {
            uri = URI.create(serverUrl.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            return null;
        }
        if (!AsciiText.equalsIgnoreCase("http", scheme)
                && !AsciiText.equalsIgnoreCase("https", scheme)) {
            return null;
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            return null;
        }
        return uri;
    }

    @Override
    public CompletableFuture<byte[]> generateTrack(IGameContext context, int durationSeconds) {
        if (closed.get()) {
            return failed("Server connector is closed");
        }
        if (endpoint == null) {
            LOGGER.error("Generation skipped; server URL is empty or not http(s)");
            return failed("Server URL is empty or not http(s)");
        }
        if (!headerSafe(apiKey)) {
            LOGGER.error("Generation skipped; API key is empty");
            return failed("API key is empty");
        }
        int seconds = clampSeconds(durationSeconds);
        String json;
        try {
            json = requestJson(context, seconds);
        } catch (RuntimeException ex) {
            LOGGER.error("Could not build generation request: {}", ex.getMessage(), ex);
            return failed("Could not build generation request");
        }
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/octet-stream")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("X-API-Key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();
        } catch (RuntimeException ex) {
            LOGGER.error("Could not create generation request: {}", ex.getMessage(), ex);
            return failed("Could not create generation request");
        }
        LOGGER.debug("Posting generation context to {} for {} seconds", endpoint, Integer.valueOf(seconds));
        CompletableFuture<byte[]> audio = new CompletableFuture<>();
        CompletableFuture<HttpResponse<byte[]>> httpFuture;
        try {
            httpFuture = client.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (RuntimeException ex) {
            LOGGER.error("Generation request was not sent: {}", ex.getMessage(), ex);
            return failed("Generation request was not sent");
        }
        InFlightGeneration flight = new InFlightGeneration(httpFuture, audio);
        inFlight.set(flight);
        httpFuture.whenComplete((response, error) -> finishGeneration(flight, response, error));
        return audio;
    }

    @Override
    public CompletableFuture<Boolean> isServerAvailable() {
        return CompletableFuture.completedFuture(Boolean.valueOf(canSend()));
    }

    @Override
    public CompletableFuture<ServerStatus> getServerStatus() {
        return CompletableFuture.completedFuture(
                new ServerStatus(canSend(), 0, timeoutSeconds * 1000L, CONNECTOR_VERSION));
    }

    @Override
    public CompletableFuture<Long> estimateGenerationTime(int durationSeconds) {
        return CompletableFuture.completedFuture(Long.valueOf(timeoutSeconds * 1000L));
    }

    @Override
    public CompletableFuture<Boolean> cancelGeneration(String requestId) {
        InFlightGeneration flight = inFlight.getAndSet(null);
        if (flight == null || flight.audio.isDone()) {
            LOGGER.debug("No in-flight generation to cancel: {}", requestId);
            return CompletableFuture.completedFuture(Boolean.FALSE);
        }
        flight.audio.completeExceptionally(new CancellationException("Generation cancelled"));
        boolean httpCancelled = flight.http.cancel(true);
        LOGGER.debug("Cancelled in-flight generation {}: httpCancelled={}", requestId,
                Boolean.valueOf(httpCancelled));
        return CompletableFuture.completedFuture(Boolean.TRUE);
    }

    @Override
    public int getMaxTrackDuration() {
        return MAX_TRACK_SECONDS;
    }

    @Override
    public long getConnectionTimeout() {
        return timeoutSeconds * 1000L;
    }

    @Override
    public void close() {
        closed.set(true);
        cancelGeneration("close");
        LOGGER.debug("Remote generation connector closed");
    }

    private void finishGeneration(
            InFlightGeneration flight, HttpResponse<byte[]> response, Throwable error) {
        inFlight.compareAndSet(flight, null);
        if (flight.audio.isDone()) {
            return;
        }
        if (isCancellation(error)) {
            flight.audio.completeExceptionally(new CancellationException("Generation cancelled"));
            return;
        }
        try {
            flight.audio.complete(readAudio(response, error));
        } catch (RuntimeException ex) {
            flight.audio.completeExceptionally(ex);
        }
    }

    private static boolean isCancellation(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof CancellationException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private byte[] readAudio(HttpResponse<byte[]> response, Throwable error) {
        if (error != null) {
            LOGGER.error("Generation request failed: {}", error.getMessage(), error);
            throw new IllegalStateException("Generation request failed: " + error.getMessage(), error);
        }
        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            LOGGER.error("Generation server returned HTTP {}", Integer.valueOf(status));
            throw new IllegalStateException("Generation server returned HTTP " + status);
        }
        byte[] audio = response.body();
        if (audio == null || audio.length == 0) {
            LOGGER.error("Generation server returned empty audio");
            throw new IllegalStateException("Generation server returned empty audio");
        }
        LOGGER.debug("Received generated audio: {} bytes", Integer.valueOf(audio.length));
        return audio;
    }

    private boolean canSend() {
        return !closed.get() && endpoint != null && headerSafe(apiKey);
    }

    private static int clampSeconds(int durationSeconds) {
        if (durationSeconds < 1) {
            return 1;
        }
        if (durationSeconds > MAX_TRACK_SECONDS) {
            return MAX_TRACK_SECONDS;
        }
        return durationSeconds;
    }

    private static boolean headerSafe(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character == '\r' || character == '\n' || character == '\0') {
                return false;
            }
        }
        return true;
    }

    private static CompletableFuture<byte[]> failed(String message) {
        return CompletableFuture.failedFuture(new IllegalStateException(message));
    }

    private static final class InFlightGeneration {
        private final CompletableFuture<HttpResponse<byte[]>> http;
        private final CompletableFuture<byte[]> audio;

        private InFlightGeneration(
                CompletableFuture<HttpResponse<byte[]>> http, CompletableFuture<byte[]> audio) {
            this.http = http;
            this.audio = audio;
        }
    }

    /**
     * Writes one JSON object with escaped strings. The first field has no comma.
     */
    private static final class JsonWriter {
        private final StringBuilder body;
        private boolean pendingComma;

        private JsonWriter(StringBuilder body) {
            this.body = body;
        }

        private void stringField(String name, String value) {
            commaAndName(name);
            appendJsonString(body, value);
        }

        private void booleanField(String name, boolean value) {
            commaAndName(name);
            body.append(value ? "true" : "false");
        }

        private void numberField(String name, int value) {
            commaAndName(name);
            body.append(value);
        }

        private void commaAndName(String name) {
            if (pendingComma) {
                body.append(',');
            }
            pendingComma = true;
            appendJsonString(body, name);
            body.append(':');
        }
    }

    private static void appendJsonString(StringBuilder body, String value) {
        if (value == null) {
            body.append("null");
            return;
        }
        body.append('"');
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            switch (character) {
                case '"':
                    body.append("\\\"");
                    break;
                case '\\':
                    body.append("\\\\");
                    break;
                case '\n':
                    body.append("\\n");
                    break;
                case '\r':
                    body.append("\\r");
                    break;
                case '\t':
                    body.append("\\t");
                    break;
                default:
                    if (character < 0x20) {
                        body.append(String.format("\\u%04x", Integer.valueOf(character)));
                    } else {
                        body.append(character);
                    }
                    break;
            }
        }
        body.append('"');
    }
}
