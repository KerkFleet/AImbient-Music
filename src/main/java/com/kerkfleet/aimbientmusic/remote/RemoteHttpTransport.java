package com.kerkfleet.aimbientmusic.remote;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPInputStream;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.ConnectionUrls;
import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Pure-Java HTTP transport for catalog, account, download, and generation calls.
 *
 * Work runs on {@link RemoteExecutor}. Redirects are not followed. Response
 * bodies are capped, gzip is decoded, and downloads land through a {@code .part}
 * file. Secrets are redacted from logs and exception messages.
 */
public final class RemoteHttpTransport implements AutoCloseable {

    private static final Logger LOGGER = LogManager.getLogger(RemoteHttpTransport.class);

    private final RemoteExecutor remoteExecutor;
    private final HttpClient client;
    private final Duration requestTimeout;
    private final Duration generationTimeout;
    private final Set<CompletableFuture<?>> inFlight = ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    /**
     * Production transport with spec timeouts.
     */
    public RemoteHttpTransport() {
        this(new RemoteExecutor(), RemoteLimits.CONNECT_TIMEOUT, RemoteLimits.REQUEST_TIMEOUT,
                RemoteLimits.GENERATION_TIMEOUT);
    }

    RemoteHttpTransport(
            RemoteExecutor remoteExecutor,
            Duration connectTimeout,
            Duration requestTimeout,
            Duration generationTimeout) {
        this.remoteExecutor = Objects.requireNonNull(remoteExecutor, "remoteExecutor cannot be null");
        this.requestTimeout = requestTimeout;
        this.generationTimeout = generationTimeout;
        this.client = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .executor(remoteExecutor.executor())
                .build();
    }

    /**
     * GET or POST and return the decoded body.
     *
     * The request is logged and started on {@link RemoteExecutor} so callers
     * such as the client tick never begin HTTP themselves.
     *
     * @param request call description
     * @return response future completed on the remote executor
     */
    public CompletableFuture<RemoteResponse> send(RemoteRequest request) {
        Objects.requireNonNull(request, "request cannot be null");
        CompletableFuture<RemoteResponse> result = new CompletableFuture<>();
        track(result);
        if (closed) {
            result.completeExceptionally(new CancellationException("Remote session ended"));
            return result;
        }
        URI uri = request.uri();
        if (!ConnectionUrls.isAllowed(uri)) {
            result.completeExceptionally(failure("Remote URL is not allowed"));
            return result;
        }
        AtomicReference<CompletableFuture<HttpResponse<InputStream>>> httpFuture = new AtomicReference<>();
        result.whenComplete((ignored, error) -> {
            if (result.isCancelled()) {
                CompletableFuture<HttpResponse<InputStream>> started = httpFuture.get();
                if (started != null) {
                    started.cancel(true);
                }
            }
        });
        try {
            remoteExecutor.execute(() -> startSend(request, result, httpFuture));
        } catch (RuntimeException ex) {
            result.completeExceptionally(failure("Remote request was not sent", ex));
        }
        return result;
    }

    private void startSend(
            RemoteRequest request,
            CompletableFuture<RemoteResponse> result,
            AtomicReference<CompletableFuture<HttpResponse<InputStream>>> httpFuture) {
        if (result.isDone() || closed) {
            if (!result.isDone()) {
                result.completeExceptionally(new CancellationException("Remote session ended"));
            }
            return;
        }
        HttpRequest httpRequest;
        try {
            httpRequest = buildRequest(request);
        } catch (RuntimeException ex) {
            result.completeExceptionally(failure("Could not create remote request", ex));
            return;
        }
        LOGGER.debug("Remote {} {}", request.method(), request.uri());
        CompletableFuture<HttpResponse<InputStream>> started;
        try {
            started = client.sendAsync(httpRequest, HttpResponse.BodyHandlers.ofInputStream());
        } catch (RuntimeException ex) {
            result.completeExceptionally(failure("Remote request was not sent", ex));
            return;
        }
        httpFuture.set(started);
        track(started);
        if (result.isCancelled() || closed) {
            started.cancel(true);
            return;
        }
        started.whenComplete((response, error) -> finishSend(request, result, response, error));
    }

    /**
     * Downloads to {@code destination} through a {@code .part} file.
     *
     * @param request     GET with optional SHA-256
     * @param destination final file path
     * @return download future
     */
    public CompletableFuture<RemoteDownload> download(RemoteRequest request, Path destination) {
        Objects.requireNonNull(destination, "destination cannot be null");
        CompletableFuture<RemoteDownload> result = new CompletableFuture<>();
        track(result);
        send(request).whenComplete((response, error) -> {
            if (result.isDone()) {
                return;
            }
            if (error != null) {
                result.completeExceptionally(unwrap(error));
                return;
            }
            remoteExecutor.execute(() -> writeDownload(request, destination, response, result));
        });
        return result;
    }

    /**
     * Cancels in-flight work and stops executor threads.
     */
    public void endSession() {
        close();
    }

    RemoteExecutor remoteExecutor() {
        return remoteExecutor;
    }

    /**
     * Runs work on the remote executor so callers such as the client tick
     * never start HTTP themselves.
     *
     * @param task work to run off the caller thread
     */
    public void execute(Runnable task) {
        remoteExecutor.execute(task);
    }

    @Override
    public void close() {
        closed = true;
        for (CompletableFuture<?> future : inFlight) {
            future.cancel(true);
        }
        inFlight.clear();
        remoteExecutor.close();
        LOGGER.debug("Remote HTTP transport closed");
    }

    private HttpRequest buildRequest(RemoteRequest request) {
        Duration timeout = request.timeout() != null
                ? request.timeout()
                : (request.generationCall() ? generationTimeout : requestTimeout);
        HttpRequest.Builder builder = HttpRequest.newBuilder(request.uri())
                .timeout(timeout)
                .header("Accept-Encoding", "gzip");
        String token = request.bearerToken();
        if (token != null && !token.isBlank() && headerSafe(token)) {
            builder.header("Authorization", "Bearer " + token);
        }
        String ifNoneMatch = request.ifNoneMatch();
        if (ifNoneMatch != null && !ifNoneMatch.isBlank() && headerSafe(ifNoneMatch)) {
            builder.header("If-None-Match", ifNoneMatch);
        }
        String accept = request.accept();
        if (accept != null && !accept.isBlank() && headerSafe(accept)) {
            builder.header("Accept", accept);
        }
        if ("POST".equals(request.method())) {
            byte[] raw = request.rawBody();
            if (raw != null) {
                String contentType = request.contentType() == null
                        ? "application/octet-stream"
                        : request.contentType();
                if (headerSafe(contentType)) {
                    builder.header("Content-Type", contentType);
                }
                builder.POST(HttpRequest.BodyPublishers.ofByteArray(raw));
            } else {
                String json = request.jsonBody() == null ? "" : request.jsonBody();
                builder.header("Content-Type", "application/json");
                builder.POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
            }
        } else {
            builder.GET();
        }
        return builder.build();
    }

    private void finishSend(
            RemoteRequest request,
            CompletableFuture<RemoteResponse> result,
            HttpResponse<InputStream> response,
            Throwable error) {
        if (result.isDone()) {
            closeQuietly(response);
            return;
        }
        if (isCancellation(error) || closed) {
            closeQuietly(response);
            result.completeExceptionally(new CancellationException("Remote request cancelled"));
            return;
        }
        if (error != null) {
            result.completeExceptionally(failure("Remote request failed", error));
            return;
        }
        try (InputStream raw = response.body()) {
            byte[] decoded = readCapped(raw, response, request.maxBytes());
            String etag = response.headers().firstValue("ETag").orElse(null);
            String retryAfter = response.headers().firstValue("Retry-After").orElse(null);
            LOGGER.debug("Remote HTTP {} returned {} bytes",
                    Integer.valueOf(response.statusCode()), Integer.valueOf(decoded.length));
            result.complete(new RemoteResponse(response.statusCode(), decoded, etag, retryAfter));
        } catch (IOException | RuntimeException ex) {
            result.completeExceptionally(failure("Remote response could not be read", ex));
        }
    }

    private void writeDownload(
            RemoteRequest request,
            Path destination,
            RemoteResponse response,
            CompletableFuture<RemoteDownload> result) {
            Path fileName = destination.getFileName();
            if (fileName == null) {
                throw failure("Remote download destination has no file name");
            }
            Path part = destination.resolveSibling(fileName.toString() + ".part");
        try {
            if (result.isCancelled() || closed) {
                result.completeExceptionally(new CancellationException("Remote download cancelled"));
                return;
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw failure("Remote download returned HTTP " + response.statusCode());
            }
            byte[] body = response.body();
            String digest = sha256Hex(body);
            String expected = request.expectedSha256();
            if (expected != null && !expected.isBlank()
                    && !AsciiText.equalsIgnoreCase(expected.trim(), digest)) {
                Files.deleteIfExists(part);
                throw failure("Remote download SHA-256 mismatch");
            }
            Path parent = destination.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(part, body);
            moveAtomically(part, destination);
            result.complete(new RemoteDownload(destination, digest, body.length));
        } catch (IOException | RuntimeException ex) {
            deleteQuietly(part);
            if (!result.isDone()) {
                result.completeExceptionally(ex instanceof RuntimeException runtime
                        ? runtime
                        : failure("Remote download failed", ex));
            }
        }
    }

    private static byte[] readCapped(InputStream raw, HttpResponse<?> response, int maxBytes)
            throws IOException {
        InputStream decoded = decode(raw, response);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = decoded.read(buffer)) >= 0) {
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException("Remote request cancelled");
            }
            total += read;
            if (total > maxBytes) {
                throw new IllegalStateException("Remote response exceeded size cap");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static InputStream decode(InputStream raw, HttpResponse<?> response) throws IOException {
        String encoding = AsciiText.lower(response.headers().firstValue("Content-Encoding").orElse(""));
        if (encoding.contains("gzip")) {
            return new GZIPInputStream(raw);
        }
        return raw == null ? new ByteArrayInputStream(new byte[0]) : raw;
    }

    static String sha256Hex(byte[] body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(body == null ? new byte[0] : body));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required", ex);
        }
    }

    private static void moveAtomically(Path part, Path destination) throws IOException {
        try {
            Files.move(part, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(part, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void track(CompletableFuture<?> future) {
        inFlight.add(future);
        future.whenComplete((ignored, error) -> inFlight.remove(future));
    }

    private static boolean headerSafe(String value) {
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character == '\r' || character == '\n' || character == '\0') {
                return false;
            }
        }
        return true;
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

    private static Throwable unwrap(Throwable error) {
        if (error instanceof java.util.concurrent.CompletionException && error.getCause() != null) {
            return error.getCause();
        }
        return error;
    }

    private static IllegalStateException failure(String message) {
        return new IllegalStateException(SecretRedactor.redact(message));
    }

    private static IllegalStateException failure(String message, Throwable cause) {
        String redactedCause = SecretRedactor.redact(cause);
        return new IllegalStateException(SecretRedactor.redact(message) + ": " + redactedCause);
    }

    private static void closeQuietly(HttpResponse<InputStream> response) {
        if (response == null || response.body() == null) {
            return;
        }
        try {
            response.body().close();
        } catch (IOException ignored) {
            LOGGER.debug("Could not close remote response body");
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            LOGGER.debug("Could not delete partial download");
        }
    }
}
