package com.kerkfleet.aimbientmusic.remote.hosted;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteResponse;
import com.kerkfleet.aimbientmusic.remote.SecretRedactor;

/**
 * Pure-Java hosted device-flow client. HTTP stays on {@link RemoteHttpTransport}.
 * Poll timing is driven by {@link #tick()} and an injected monotonic clock.
 */
public final class HostedDeviceFlowClient implements AutoCloseable {

    static final long RATE_LIMIT_WAIT_MS = TimeUnit.SECONDS.toMillis(60);
    static final int MAX_POLL_NETWORK_RETRIES = 3;
    static final int SLOW_DOWN_FALLBACK_SECONDS = 5;

    private static final Logger LOGGER = LogManager.getLogger(HostedDeviceFlowClient.class);
    private static final int JSON_MAX_BYTES = RemoteLimits.CATALOG_JSON_MAX_BYTES;

    private final RemoteHttpTransport transport;
    private final URI serverUrl;
    private final LongSupplier nanoTime;
    private final Duration requestTimeout;

    private DeviceFlowSnapshot snapshot = DeviceFlowSnapshot.idle();
    private long sessionSeq;
    private boolean closed;
    private boolean requestInFlight;
    private String deviceCode;
    private String userCode;
    private String verificationUri;
    private String verificationUriComplete;
    private boolean verificationUrlsValid;
    private int intervalSeconds;
    private long expiresAtNanos;
    private long nextActionNanos;
    private int pollNetworkFailures;
    private CompletableFuture<DeviceFlowSnapshot> inFlight = completedIdle();

    /**
     * @param transport HTTP transport
     * @param serverUrl hosted API base URL
     * @param nanoTime  monotonic nanosecond clock
     */
    public HostedDeviceFlowClient(
            RemoteHttpTransport transport, URI serverUrl, LongSupplier nanoTime) {
        this(transport, serverUrl, nanoTime, RemoteLimits.REQUEST_TIMEOUT);
    }

    HostedDeviceFlowClient(
            RemoteHttpTransport transport,
            URI serverUrl,
            LongSupplier nanoTime,
            Duration requestTimeout) {
        this.transport = Objects.requireNonNull(transport, "transport cannot be null");
        this.serverUrl = Objects.requireNonNull(serverUrl, "serverUrl cannot be null");
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime cannot be null");
        this.requestTimeout = requestTimeout == null ? RemoteLimits.REQUEST_TIMEOUT : requestTimeout;
    }

    /**
     * Current immutable session snapshot.
     *
     * @return snapshot
     */
    public synchronized DeviceFlowSnapshot snapshot() {
        return snapshot;
    }

    /**
     * Starts one device-flow session. A previous active session is cancelled.
     *
     * @return snapshot after the start response
     */
    public CompletableFuture<DeviceFlowSnapshot> start() {
        final long seq;
        synchronized (this) {
            if (closed) {
                return CompletableFuture.completedFuture(snapshot);
            }
            seq = ++sessionSeq;
            resetSessionLocked();
            snapshot = startingSnapshot();
            requestInFlight = true;
            LOGGER.debug("Device flow state {}", DeviceFlowState.STARTING);
        }
        RemoteRequest request = RemoteRequest.postJson(
                HostedUris.deviceStart(serverUrl), "", null, false, JSON_MAX_BYTES)
                .withTimeout(requestTimeout);
        CompletableFuture<DeviceFlowSnapshot> future = transport.send(request)
                .handle((response, error) -> finishStart(seq, response, error));
        synchronized (this) {
            inFlight = future;
        }
        return future;
    }

    /**
     * Advances expiry, rate-limit waits, and due polls using the injected clock.
     *
     * @return snapshot after any work started by this tick
     */
    public CompletableFuture<DeviceFlowSnapshot> tick() {
        final long seq;
        synchronized (this) {
            if (closed || snapshot.state() != DeviceFlowState.AUTHORIZING) {
                return CompletableFuture.completedFuture(refreshRemainingLocked());
            }
            if (expireIfDueLocked()) {
                return CompletableFuture.completedFuture(snapshot);
            }
            if (requestInFlight) {
                return inFlight.thenApply(current -> current);
            }
            if (nanoTime.getAsLong() < nextActionNanos) {
                return CompletableFuture.completedFuture(refreshRemainingLocked());
            }
            seq = sessionSeq;
            requestInFlight = true;
        }
        return sendPoll(seq);
    }

    /**
     * Cancels the active session. Late HTTP responses are dropped.
     */
    public synchronized void cancel() {
        if (closed) {
            return;
        }
        sessionSeq++;
        requestInFlight = false;
        deviceCode = null;
        snapshot = new DeviceFlowSnapshot(
                DeviceFlowState.CANCELLED, "", null, null, null, false, 0, 0L, null);
        LOGGER.debug("Device flow state {}", DeviceFlowState.CANCELLED);
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        cancel();
        closed = true;
    }

    private CompletableFuture<DeviceFlowSnapshot> sendPoll(long seq) {
        String code;
        synchronized (this) {
            code = deviceCode;
        }
        if (code == null || code.isBlank()) {
            return CompletableFuture.completedFuture(fail(seq, DeviceFlowMessages.GENERIC_ERROR));
        }
        RemoteRequest request = RemoteRequest.postJson(
                HostedUris.devicePoll(serverUrl),
                DeviceFlowJson.pollRequestBody(code),
                null,
                false,
                JSON_MAX_BYTES)
                .withTimeout(requestTimeout);
        CompletableFuture<DeviceFlowSnapshot> future = transport.send(request)
                .handle((response, error) -> finishPoll(seq, response, error));
        synchronized (this) {
            inFlight = future;
        }
        return future;
    }

    private DeviceFlowSnapshot finishStart(long seq, RemoteResponse response, Throwable error) {
        synchronized (this) {
            if (!isCurrent(seq)) {
                return snapshot;
            }
            requestInFlight = false;
        }
        if (error != null || response == null) {
            LOGGER.debug("Device flow start failed: {}", SecretRedactor.redact(error));
            return fail(seq, DeviceFlowMessages.UNREACHABLE);
        }
        int status = response.statusCode();
        LOGGER.debug("Device flow start HTTP {}", Integer.valueOf(status));
        if (status == 429) {
            return fail(seq, DeviceFlowMessages.START_RATE_LIMITED);
        }
        if (status < 200 || status >= 300) {
            return fail(seq, DeviceFlowMessages.GENERIC_ERROR);
        }
        try {
            DeviceFlowStart parsed = DeviceFlowJson.parseStart(bodyText(response));
            return applyStart(seq, parsed);
        } catch (RuntimeException ex) {
            LOGGER.debug("Device flow start body was not usable");
            return fail(seq, DeviceFlowMessages.GENERIC_ERROR);
        }
    }

    private DeviceFlowSnapshot applyStart(long seq, DeviceFlowStart parsed) {
        synchronized (this) {
            if (!isCurrent(seq)) {
                return snapshot;
            }
            deviceCode = parsed.deviceCode();
            userCode = parsed.userCode();
            verificationUri = parsed.verificationUri();
            verificationUriComplete = parsed.verificationUriComplete();
            verificationUrlsValid = SignInUrls.startUrlsValid(parsed, serverUrl);
            intervalSeconds = parsed.intervalSeconds();
            long now = nanoTime.getAsLong();
            expiresAtNanos = now + TimeUnit.SECONDS.toNanos(parsed.expiresInSeconds());
            nextActionNanos = now + TimeUnit.SECONDS.toNanos(intervalSeconds);
            pollNetworkFailures = 0;
            String status = verificationUrlsValid
                    ? DeviceFlowMessages.WAITING
                    : DeviceFlowMessages.LINK_UNVERIFIED;
            snapshot = authorizingSnapshot(status);
            LOGGER.debug("Device flow state {}", DeviceFlowState.AUTHORIZING);
            return snapshot;
        }
    }

    private DeviceFlowSnapshot finishPoll(long seq, RemoteResponse response, Throwable error) {
        synchronized (this) {
            if (!isCurrent(seq)) {
                return snapshot;
            }
            requestInFlight = false;
            if (expireIfDueLocked()) {
                return snapshot;
            }
        }
        if (error != null || response == null) {
            LOGGER.debug("Device flow poll failed: {}", SecretRedactor.redact(error));
            return retryOrFailPoll(seq);
        }
        int status = response.statusCode();
        LOGGER.debug("Device flow poll HTTP {}", Integer.valueOf(status));
        if (status == 429) {
            return waitAfterRateLimit(seq);
        }
        if (status < 200 || status >= 300) {
            return fail(seq, DeviceFlowMessages.GENERIC_ERROR);
        }
        try {
            DeviceFlowPoll parsed = DeviceFlowJson.parsePoll(bodyText(response));
            return applyPoll(seq, parsed);
        } catch (RuntimeException ex) {
            LOGGER.debug("Device flow poll body was not usable");
            return fail(seq, DeviceFlowMessages.GENERIC_ERROR);
        }
    }

    private DeviceFlowSnapshot applyPoll(long seq, DeviceFlowPoll parsed) {
        synchronized (this) {
            if (!isCurrent(seq)) {
                return snapshot;
            }
            pollNetworkFailures = 0;
            return switch (parsed.status()) {
                case AUTHORIZATION_PENDING -> {
                    scheduleNextPollLocked(intervalSeconds);
                    snapshot = authorizingSnapshot(DeviceFlowMessages.WAITING);
                    yield snapshot;
                }
                case SLOW_DOWN -> {
                    intervalSeconds = parsed.intervalSeconds() == null
                            ? intervalSeconds + SLOW_DOWN_FALLBACK_SECONDS
                            : parsed.intervalSeconds().intValue();
                    scheduleNextPollLocked(intervalSeconds);
                    snapshot = authorizingSnapshot(DeviceFlowMessages.SLOWING_DOWN);
                    yield snapshot;
                }
                case APPROVED -> {
                    snapshot = new DeviceFlowSnapshot(
                            DeviceFlowState.SAVING,
                            DeviceFlowMessages.WAITING,
                            userCode,
                            verificationUri,
                            verificationUriComplete,
                            verificationUrlsValid,
                            intervalSeconds,
                            remainingMillisLocked(),
                            parsed.token());
                    LOGGER.debug("Device flow state {}", DeviceFlowState.SAVING);
                    yield snapshot;
                }
                case EXPIRED -> endLocked(DeviceFlowState.EXPIRED, DeviceFlowMessages.EXPIRED);
                case DENIED -> endLocked(DeviceFlowState.DENIED, DeviceFlowMessages.DENIED);
            };
        }
    }

    private DeviceFlowSnapshot waitAfterRateLimit(long seq) {
        synchronized (this) {
            if (!isCurrent(seq)) {
                return snapshot;
            }
            nextActionNanos = nanoTime.getAsLong() + TimeUnit.MILLISECONDS.toNanos(RATE_LIMIT_WAIT_MS);
            snapshot = authorizingSnapshot(DeviceFlowMessages.POLL_RATE_LIMITED);
            return snapshot;
        }
    }

    private DeviceFlowSnapshot retryOrFailPoll(long seq) {
        synchronized (this) {
            if (!isCurrent(seq)) {
                return snapshot;
            }
            pollNetworkFailures++;
            if (pollNetworkFailures > MAX_POLL_NETWORK_RETRIES) {
                return failLocked(DeviceFlowMessages.UNREACHABLE);
            }
            scheduleNextPollLocked(intervalSeconds);
            snapshot = authorizingSnapshot(DeviceFlowMessages.WAITING);
            return snapshot;
        }
    }

    private DeviceFlowSnapshot fail(long seq, String message) {
        synchronized (this) {
            if (!isCurrent(seq)) {
                return snapshot;
            }
            return failLocked(message);
        }
    }

    private DeviceFlowSnapshot failLocked(String message) {
        deviceCode = null;
        snapshot = new DeviceFlowSnapshot(
                DeviceFlowState.ERROR,
                message,
                userCode,
                verificationUri,
                verificationUriComplete,
                verificationUrlsValid,
                intervalSeconds,
                remainingMillisLocked(),
                null);
        LOGGER.debug("Device flow state {}", DeviceFlowState.ERROR);
        return snapshot;
    }

    private DeviceFlowSnapshot endLocked(DeviceFlowState state, String message) {
        deviceCode = null;
        snapshot = new DeviceFlowSnapshot(
                state,
                message,
                userCode,
                verificationUri,
                verificationUriComplete,
                verificationUrlsValid,
                intervalSeconds,
                0L,
                null);
        LOGGER.debug("Device flow state {}", state);
        return snapshot;
    }

    private boolean expireIfDueLocked() {
        if (snapshot.state() != DeviceFlowState.AUTHORIZING) {
            return false;
        }
        if (nanoTime.getAsLong() < expiresAtNanos) {
            snapshot = refreshRemainingLocked();
            return false;
        }
        endLocked(DeviceFlowState.EXPIRED, DeviceFlowMessages.EXPIRED);
        return true;
    }

    private void scheduleNextPollLocked(int seconds) {
        nextActionNanos = nanoTime.getAsLong() + TimeUnit.SECONDS.toNanos(seconds);
    }

    private DeviceFlowSnapshot authorizingSnapshot(String status) {
        return new DeviceFlowSnapshot(
                DeviceFlowState.AUTHORIZING,
                status,
                userCode,
                verificationUri,
                verificationUriComplete,
                verificationUrlsValid,
                intervalSeconds,
                remainingMillisLocked(),
                null);
    }

    private DeviceFlowSnapshot startingSnapshot() {
        return new DeviceFlowSnapshot(
                DeviceFlowState.STARTING,
                DeviceFlowMessages.CONTACTING,
                null,
                null,
                null,
                false,
                0,
                0L,
                null);
    }

    private DeviceFlowSnapshot refreshRemainingLocked() {
        if (snapshot.state() != DeviceFlowState.AUTHORIZING) {
            return snapshot;
        }
        snapshot = authorizingSnapshot(snapshot.statusText());
        return snapshot;
    }

    private long remainingMillisLocked() {
        if (expiresAtNanos <= 0L) {
            return 0L;
        }
        long remaining = TimeUnit.NANOSECONDS.toMillis(expiresAtNanos - nanoTime.getAsLong());
        return Math.max(0L, remaining);
    }

    private void resetSessionLocked() {
        requestInFlight = false;
        deviceCode = null;
        userCode = null;
        verificationUri = null;
        verificationUriComplete = null;
        verificationUrlsValid = false;
        intervalSeconds = 0;
        expiresAtNanos = 0L;
        nextActionNanos = 0L;
        pollNetworkFailures = 0;
    }

    private boolean isCurrent(long seq) {
        return !closed && seq == sessionSeq;
    }

    private static String bodyText(RemoteResponse response) {
        return new String(response.body(), StandardCharsets.UTF_8);
    }

    private static CompletableFuture<DeviceFlowSnapshot> completedIdle() {
        return CompletableFuture.completedFuture(DeviceFlowSnapshot.idle());
    }
}
