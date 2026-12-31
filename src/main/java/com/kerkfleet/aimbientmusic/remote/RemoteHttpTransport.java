package com.kerkfleet.aimbientmusic.remote;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPInputStream;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.ConnectionUrls;
import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Pure-Java HTTP transport for catalog, account, download, and generation calls.
 *
 * Work runs on {@link RemoteExecutor}. HTTP 302 redirects are followed only
 * when the {@code Location} target is on the host allowlist. Response bodies
 * are capped, gzip is decoded, and downloads stream to a {@code .part}
 * file before they are moved into place. Secrets are redacted from logs
 * and exception messages.
 */
public final class RemoteHttpTransport implements AutoCloseable {

    private static final Logger LOGGER = LogManager.getLogger(RemoteHttpTransport.class);

    static final int MAX_REDIRECTS = 5;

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
        AtomicReference<CompletableFuture<HttpResponse<byte[]>>> httpFuture = new AtomicReference<>();
        result.whenComplete((ignored, error) -> {
            if (result.isCancelled()) {
                CompletableFuture<HttpResponse<byte[]>> started = httpFuture.get();
                if (started != null) {
                    started.cancel(true);
                }
            }
        });
        try {
            remoteExecutor.execute(() -> startSend(request, result, httpFuture, 0));
        } catch (RuntimeException ex) {
            result.completeExceptionally(failure("Remote request was not sent", ex));
        }
        return result;
    }

    private void startSend(
            RemoteRequest request,
            CompletableFuture<RemoteResponse> result,
            AtomicReference<CompletableFuture<HttpResponse<byte[]>>> httpFuture,
            int hops) {
        if (result.isDone() || closed) {
            if (!result.isDone()) {
                result.completeExceptionally(new CancellationException("Remote session ended"));
            }
            return;
        }
        if (!ConnectionUrls.isAllowed(request.uri())) {
            result.completeExceptionally(failure("Remote URL is not allowed"));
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
        CompletableFuture<HttpResponse<byte[]>> started;
        try {
            started = client.sendAsync(httpRequest, info -> bodySubscriber(info, request.maxBytes()));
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
        started.whenComplete((response, error) -> finishOrRedirect(
                request, result, httpFuture, hops, response, error));
    }

    private void finishOrRedirect(
            RemoteRequest request,
            CompletableFuture<RemoteResponse> result,
            AtomicReference<CompletableFuture<HttpResponse<byte[]>>> httpFuture,
            int hops,
            HttpResponse<byte[]> response,
            Throwable error) {
        if (result.isDone()) {
            return;
        }
        if (error == null
                && response != null
                && response.statusCode() == 302
                && "GET".equals(request.method())) {
            followRedirect(request, result, httpFuture, hops, response);
            return;
        }
        finishSend(request, result, response, error);
    }

    private void followRedirect(
            RemoteRequest request,
            CompletableFuture<RemoteResponse> result,
            AtomicReference<CompletableFuture<HttpResponse<byte[]>>> httpFuture,
            int hops,
            HttpResponse<byte[]> response) {
        if (hops >= MAX_REDIRECTS) {
            result.completeExceptionally(failure("Remote redirect limit exceeded"));
            return;
        }
        URI next = redirectTarget(request.uri(), response);
        if (next == null || !ConnectionUrls.isAllowed(next)) {
            result.completeExceptionally(failure("Remote redirect target is not allowed"));
            return;
        }
        RemoteRequest redirected = request.withUri(next);
        if (!sameHost(request.uri(), next)) {
            redirected = redirected.withBearerToken(null);
        }
        RemoteRequest nextRequest = redirected;
        try {
            remoteExecutor.execute(() -> startSend(nextRequest, result, httpFuture, hops + 1));
        } catch (RuntimeException ex) {
            result.completeExceptionally(failure("Remote redirect was not sent", ex));
        }
    }

    static URI redirectTarget(URI current, HttpResponse<?> response) {
        if (current == null || response == null) {
            return null;
        }
        String location = response.headers().firstValue("Location").orElse(null);
        if (location == null || location.isBlank()) {
            return null;
        }
        try {
            return current.resolve(location.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static boolean sameHost(URI left, URI right) {
        if (left == null || right == null || left.getHost() == null || right.getHost() == null) {
            return false;
        }
        return AsciiText.equalsIgnoreCase(left.getHost(), right.getHost());
    }

    /**
     * Downloads to {@code destination} through a {@code .part} file.
     *
     * Bytes are written as they arrive. The decoded body is not assembled in
     * memory.
     *
     * @param request     GET with optional SHA-256
     * @param destination final file path
     * @return download future
     */
    public CompletableFuture<RemoteDownload> download(RemoteRequest request, Path destination) {
        Objects.requireNonNull(destination, "destination cannot be null");
        CompletableFuture<RemoteDownload> result = new CompletableFuture<>();
        track(result);
        Path fileName = destination.getFileName();
        if (fileName == null) {
            result.completeExceptionally(failure("Remote download destination has no file name"));
            return result;
        }
        Path part = destination.resolveSibling(fileName.toString() + ".part");
        AtomicReference<CompletableFuture<RemoteFileBody>> httpFuture = new AtomicReference<>();
        result.whenComplete((ignored, error) -> {
            if (result.isCancelled()) {
                CompletableFuture<RemoteFileBody> started = httpFuture.get();
                if (started != null) {
                    started.cancel(true);
                }
                deleteQuietly(part);
            }
        });
        CompletableFuture<RemoteFileBody> sent = sendToFile(request, part);
        httpFuture.set(sent);
        if (result.isCancelled()) {
            sent.cancel(true);
            deleteQuietly(part);
        }
        sent.whenComplete((response, error) -> {
            if (result.isDone()) {
                deleteQuietly(part);
                return;
            }
            if (error != null) {
                deleteQuietly(part);
                result.completeExceptionally(unwrap(error));
                return;
            }
            try {
                remoteExecutor.execute(() -> finishDownload(request, destination, part, response, result));
            } catch (RuntimeException ex) {
                deleteQuietly(part);
                result.completeExceptionally(failure("Remote download was not finished", ex));
            }
        });
        return result;
    }

    /**
     * Sends the request and streams the decoded body to {@code tempFile}.
     *
     * Callers own {@code tempFile} after success. Failures and cancel delete it.
     * JSON and other small {@link #send(RemoteRequest)} bodies stay in memory.
     *
     * @param request  call description
     * @param tempFile destination for the decoded body
     * @return file-body future completed on the remote executor
     */
    public CompletableFuture<RemoteFileBody> sendToFile(RemoteRequest request, Path tempFile) {
        Objects.requireNonNull(request, "request cannot be null");
        Objects.requireNonNull(tempFile, "tempFile cannot be null");
        CompletableFuture<RemoteFileBody> result = new CompletableFuture<>();
        track(result);
        if (closed) {
            deleteQuietly(tempFile);
            result.completeExceptionally(new CancellationException("Remote session ended"));
            return result;
        }
        URI uri = request.uri();
        if (!ConnectionUrls.isAllowed(uri)) {
            deleteQuietly(tempFile);
            result.completeExceptionally(failure("Remote URL is not allowed"));
            return result;
        }
        AtomicReference<CompletableFuture<HttpResponse<Path>>> httpFuture = new AtomicReference<>();
        result.whenComplete((ignored, error) -> {
            if (result.isCancelled()) {
                CompletableFuture<HttpResponse<Path>> started = httpFuture.get();
                if (started != null) {
                    started.cancel(true);
                }
                deleteQuietly(tempFile);
            }
        });
        try {
            remoteExecutor.execute(() -> startSendToFile(request, tempFile, result, httpFuture, 0));
        } catch (RuntimeException ex) {
            deleteQuietly(tempFile);
            result.completeExceptionally(failure("Remote request was not sent", ex));
        }
        return result;
    }

    /**
     * Peak extra body bytes held while streaming a download on this JVM.
     *
     * @return peak held bytes since the last reset
     */
    static long peakStreamHeldBytes() {
        return RemoteStreamIo.peakHeldBytes();
    }

    /**
     * Clears the streamed-download memory probe.
     */
    static void resetStreamMemoryProbe() {
        RemoteStreamIo.resetPeakHeldBytes();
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
            HttpResponse<byte[]> response,
            Throwable error) {
        if (result.isDone()) {
            return;
        }
        if (isCancellation(error) || closed) {
            result.completeExceptionally(new CancellationException("Remote request cancelled"));
            return;
        }
        if (error != null) {
            result.completeExceptionally(failure("Remote request failed", error));
            return;
        }
        try {
            byte[] decoded = decodeCapped(response.body(), response, request.maxBytes());
            String etag = response.headers().firstValue("ETag").orElse(null);
            String retryAfter = response.headers().firstValue("Retry-After").orElse(null);
            LOGGER.debug("Remote HTTP {} returned {} bytes",
                    Integer.valueOf(response.statusCode()), Integer.valueOf(decoded.length));
            result.complete(new RemoteResponse(response.statusCode(), decoded, etag, retryAfter));
        } catch (IOException | RuntimeException ex) {
            result.completeExceptionally(failure("Remote response could not be read", ex));
        }
    }

    private void startSendToFile(
            RemoteRequest request,
            Path tempFile,
            CompletableFuture<RemoteFileBody> result,
            AtomicReference<CompletableFuture<HttpResponse<Path>>> httpFuture,
            int hops) {
        if (result.isDone() || closed) {
            deleteQuietly(tempFile);
            if (!result.isDone()) {
                result.completeExceptionally(new CancellationException("Remote session ended"));
            }
            return;
        }
        if (!ConnectionUrls.isAllowed(request.uri())) {
            deleteQuietly(tempFile);
            result.completeExceptionally(failure("Remote URL is not allowed"));
            return;
        }
        HttpRequest httpRequest;
        try {
            httpRequest = buildRequest(request);
        } catch (RuntimeException ex) {
            deleteQuietly(tempFile);
            result.completeExceptionally(failure("Could not create remote request", ex));
            return;
        }
        LOGGER.debug("Remote {} {}", request.method(), request.uri());
        CompletableFuture<HttpResponse<Path>> started;
        try {
            started = client.sendAsync(httpRequest, info -> fileBodySubscriber(info, request.maxBytes(), tempFile));
        } catch (RuntimeException ex) {
            deleteQuietly(tempFile);
            result.completeExceptionally(failure("Remote request was not sent", ex));
            return;
        }
        httpFuture.set(started);
        track(started);
        if (result.isCancelled() || closed) {
            started.cancel(true);
            deleteQuietly(tempFile);
            return;
        }
        started.whenComplete((response, error) -> finishOrRedirectFile(
                request, tempFile, result, httpFuture, hops, response, error));
    }

    private void finishOrRedirectFile(
            RemoteRequest request,
            Path tempFile,
            CompletableFuture<RemoteFileBody> result,
            AtomicReference<CompletableFuture<HttpResponse<Path>>> httpFuture,
            int hops,
            HttpResponse<Path> response,
            Throwable error) {
        if (result.isDone()) {
            deleteQuietly(tempFile);
            return;
        }
        if (error == null
                && response != null
                && response.statusCode() == 302
                && "GET".equals(request.method())) {
            deleteQuietly(tempFile);
            followRedirectFile(request, tempFile, result, httpFuture, hops, response);
            return;
        }
        finishSendToFile(request, tempFile, result, response, error);
    }

    private void followRedirectFile(
            RemoteRequest request,
            Path tempFile,
            CompletableFuture<RemoteFileBody> result,
            AtomicReference<CompletableFuture<HttpResponse<Path>>> httpFuture,
            int hops,
            HttpResponse<Path> response) {
        if (hops >= MAX_REDIRECTS) {
            result.completeExceptionally(failure("Remote redirect limit exceeded"));
            return;
        }
        URI next = redirectTarget(request.uri(), response);
        if (next == null || !ConnectionUrls.isAllowed(next)) {
            result.completeExceptionally(failure("Remote redirect target is not allowed"));
            return;
        }
        RemoteRequest redirected = request.withUri(next);
        if (!sameHost(request.uri(), next)) {
            redirected = redirected.withBearerToken(null);
        }
        RemoteRequest nextRequest = redirected;
        try {
            remoteExecutor.execute(() -> startSendToFile(nextRequest, tempFile, result, httpFuture, hops + 1));
        } catch (RuntimeException ex) {
            result.completeExceptionally(failure("Remote redirect was not sent", ex));
        }
    }

    private void finishSendToFile(
            RemoteRequest request,
            Path tempFile,
            CompletableFuture<RemoteFileBody> result,
            HttpResponse<Path> response,
            Throwable error) {
        if (result.isDone()) {
            deleteQuietly(tempFile);
            return;
        }
        if (isCancellation(error) || closed) {
            deleteQuietly(tempFile);
            result.completeExceptionally(new CancellationException("Remote request cancelled"));
            return;
        }
        if (error != null) {
            deleteQuietly(tempFile);
            result.completeExceptionally(failure("Remote request failed", error));
            return;
        }
        try {
            if (isGzip(response)) {
                RemoteStreamIo.decodeGzipFile(tempFile, request.maxBytes());
            } else if (Files.size(tempFile) > request.maxBytes()) {
                throw RemoteStreamIo.sizeCap();
            }
            String digest = RemoteStreamIo.sha256Hex(tempFile);
            long bytes = Files.size(tempFile);
            String etag = response.headers().firstValue("ETag").orElse(null);
            String retryAfter = response.headers().firstValue("Retry-After").orElse(null);
            LOGGER.debug("Remote HTTP {} returned {} bytes",
                    Integer.valueOf(response.statusCode()), Long.valueOf(bytes));
            result.complete(new RemoteFileBody(
                    response.statusCode(), tempFile, digest, bytes, etag, retryAfter));
        } catch (IOException | RuntimeException ex) {
            deleteQuietly(tempFile);
            result.completeExceptionally(failure("Remote response could not be read", ex));
        }
    }

    private void finishDownload(
            RemoteRequest request,
            Path destination,
            Path part,
            RemoteFileBody response,
            CompletableFuture<RemoteDownload> result) {
        try {
            if (result.isCancelled() || closed) {
                deleteQuietly(part);
                result.completeExceptionally(new CancellationException("Remote download cancelled"));
                return;
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw failure("Remote download returned HTTP " + response.statusCode());
            }
            String digest = response.sha256();
            String expected = request.expectedSha256();
            if (expected != null && !expected.isBlank()
                    && !AsciiText.equalsIgnoreCase(expected.trim(), digest)) {
                throw failure("Remote download SHA-256 mismatch");
            }
            Path parent = destination.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            moveAtomically(part, destination);
            result.complete(new RemoteDownload(destination, digest, response.bytes()));
        } catch (IOException | RuntimeException ex) {
            deleteQuietly(part);
            if (!result.isDone()) {
                result.completeExceptionally(ex instanceof RuntimeException runtime
                        ? runtime
                        : failure("Remote download failed", ex));
            }
        }
    }

    private static byte[] decodeCapped(byte[] raw, HttpResponse<?> response, int maxBytes) throws IOException {
        byte[] body = raw == null ? new byte[0] : raw;
        if (!isGzip(response)) {
            if (body.length > maxBytes) {
                throw sizeCap();
            }
            return body;
        }
        return readCapped(new ByteArrayInputStream(body), response, maxBytes);
    }

    private static byte[] readCapped(InputStream raw, HttpResponse<?> response, int maxBytes)
            throws IOException {
        InputStream decoded = decode(raw, response);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        while (true) {
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException("Remote request cancelled");
            }
            long room = (long) maxBytes + 1L - total;
            if (room <= 0L) {
                throw sizeCap();
            }
            int read = decoded.read(buffer, 0, (int) Math.min(buffer.length, room));
            if (read < 0) {
                break;
            }
            if (read == 0) {
                continue;
            }
            total += read;
            if (total > maxBytes) {
                throw sizeCap();
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static boolean isGzip(HttpResponse<?> response) {
        String encoding = AsciiText.lower(response.headers().firstValue("Content-Encoding").orElse(""));
        return encoding.contains("gzip");
    }

    private static InputStream decode(InputStream raw, HttpResponse<?> response) throws IOException {
        if (isGzip(response)) {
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

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            LOGGER.debug("Could not delete partial download");
        }
    }

    private static HttpResponse.BodySubscriber<byte[]> bodySubscriber(
            HttpResponse.ResponseInfo info,
            int maxBytes) {
        long advertised = info.headers().firstValueAsLong("Content-Length").orElse(-1L);
        if (advertised > maxBytes) {
            return new RejectingSubscriber();
        }
        int knownLength = advertised >= 0L ? (int) advertised : -1;
        return new CappedSubscriber(maxBytes, knownLength);
    }

    private static HttpResponse.BodySubscriber<Path> fileBodySubscriber(
            HttpResponse.ResponseInfo info,
            int maxBytes,
            Path tempFile) {
        long advertised = info.headers().firstValueAsLong("Content-Length").orElse(-1L);
        if (advertised > maxBytes) {
            return new RemoteRejectingFileSubscriber();
        }
        return new RemoteFileBodySubscriber(maxBytes, tempFile);
    }

    private static IllegalStateException sizeCap() {
        return new IllegalStateException("Remote response exceeded size cap");
    }

    /**
     * Fails a response whose Content-Length is already over the cap.
     *
     * The body is not read, so an oversized WAV does not stall the client window.
     */
    private static final class RejectingSubscriber implements HttpResponse.BodySubscriber<byte[]> {

        private final CompletableFuture<byte[]> future = new CompletableFuture<>();

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            future.completeExceptionally(sizeCap());
            subscription.cancel();
        }

        @Override
        public void onNext(List<ByteBuffer> item) {
            future.completeExceptionally(sizeCap());
        }

        @Override
        public void onError(Throwable throwable) {
            future.completeExceptionally(new IllegalStateException("Remote response exceeded size cap", throwable));
        }

        @Override
        public void onComplete() {
            future.completeExceptionally(sizeCap());
        }

        @Override
        public CompletableFuture<byte[]> getBody() {
            return future;
        }
    }

    /**
     * Copies a response body until {@code maxBytes}, then stops.
     *
     * A missing or under-cap Content-Length is not trusted. Reading ends at
     * {@code maxBytes + 1} and fails with the size-cap error. Gzip responses
     * that fit on the wire are still decoded with the same cap.
     */
    private static final class CappedSubscriber implements HttpResponse.BodySubscriber<byte[]> {

        private final int maxBytes;
        private final byte[] exact;
        private final List<byte[]> chunks;
        private final CompletableFuture<byte[]> future = new CompletableFuture<>();
        private final AtomicBoolean done = new AtomicBoolean();
        private volatile Flow.Subscription subscription;
        private long received;
        private int filled;

        private CappedSubscriber(int maxBytes, int knownLength) {
            this.maxBytes = maxBytes;
            if (knownLength >= 0) {
                this.exact = new byte[knownLength];
                this.chunks = List.of();
            } else {
                this.exact = null;
                this.chunks = new java.util.ArrayList<>();
            }
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            Objects.requireNonNull(subscription, "subscription cannot be null");
            if (done.get()) {
                subscription.cancel();
                return;
            }
            this.subscription = subscription;
            subscription.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(List<ByteBuffer> item) {
            if (item == null || done.get()) {
                return;
            }
            for (ByteBuffer buffer : item) {
                if (buffer == null || done.get()) {
                    continue;
                }
                accept(buffer);
                if (done.get()) {
                    return;
                }
            }
        }

        @Override
        public void onError(Throwable throwable) {
            if (!done.compareAndSet(false, true)) {
                return;
            }
            future.completeExceptionally(throwable);
        }

        @Override
        public void onComplete() {
            if (!done.compareAndSet(false, true)) {
                return;
            }
            future.complete(assemble());
        }

        @Override
        public CompletableFuture<byte[]> getBody() {
            return future;
        }

        private void accept(ByteBuffer buffer) {
            int remaining = buffer.remaining();
            if (remaining <= 0) {
                return;
            }
            long room = (long) maxBytes + 1L - received;
            if (room <= 0L) {
                fail(sizeCap());
                return;
            }
            int take = (int) Math.min(remaining, Math.min(room, Integer.MAX_VALUE));
            if (exact != null) {
                int space = exact.length - filled;
                int copy = Math.min(take, Math.max(0, space));
                if (copy > 0) {
                    buffer.get(exact, filled, copy);
                    filled += copy;
                    received += copy;
                }
                if (copy < take || received > maxBytes) {
                    fail(sizeCap());
                }
                return;
            }
            byte[] chunk = new byte[take];
            buffer.get(chunk);
            chunks.add(chunk);
            received += take;
            if (received > maxBytes) {
                fail(sizeCap());
            }
        }

        private byte[] assemble() {
            if (exact != null) {
                if (filled == exact.length) {
                    return exact;
                }
                byte[] body = new byte[filled];
                System.arraycopy(exact, 0, body, 0, filled);
                return body;
            }
            byte[] body = new byte[(int) received];
            int offset = 0;
            for (byte[] chunk : chunks) {
                System.arraycopy(chunk, 0, body, offset, chunk.length);
                offset += chunk.length;
            }
            return body;
        }

        private void fail(IllegalStateException error) {
            if (!done.compareAndSet(false, true)) {
                return;
            }
            future.completeExceptionally(error);
            Flow.Subscription current = subscription;
            if (current != null) {
                current.cancel();
            }
        }
    }
}
