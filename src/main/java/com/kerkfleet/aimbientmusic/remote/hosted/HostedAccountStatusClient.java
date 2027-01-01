package com.kerkfleet.aimbientmusic.remote.hosted;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.HostAllowlist;
import com.kerkfleet.aimbientmusic.contract.v1.AccountStatusV1;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.contract.v1.ContractV1Codec;
import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteResponse;
import com.kerkfleet.aimbientmusic.remote.SecretRedactor;
import com.kerkfleet.aimbientmusic.remote.catalog.CatalogParse;

/**
 * Hosted {@code GET /v1/account/status} client and Library Pass catalog resolver.
 *
 * Status is refreshed on session start, at most every 15 minutes, and after
 * {@code 402}. HTTP {@code 503} records a capped cooldown. Unknown JSON fields
 * are ignored by the {@code v1} codec.
 */
public final class HostedAccountStatusClient {

    static final long REFRESH_INTERVAL_MS = TimeUnit.MINUTES.toMillis(15);
    static final long STATUS_BACKOFF_CAP_MS = 300_000L;
    private static final long[] STATUS_BACKOFF_MS = {
        2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 64_000L, 128_000L, 256_000L, STATUS_BACKOFF_CAP_MS
    };

    private static final Logger LOGGER = LogManager.getLogger(HostedAccountStatusClient.class);

    private final RemoteHttpTransport transport;
    private final URI serverUrl;
    private final String token;
    private final LongSupplier nanoTime;
    private final Clock wallClock;

    private HostedAccountSnapshot snapshot = HostedAccountSnapshot.unauthenticated();
    private Long lastRefreshNanos;
    private boolean started;
    private long refreshSeq;
    private long appliedSeq;
    private int statusFailures;
    private Long cooldownUntilNanos;
    private CompletableFuture<HostedAccountSnapshot> inFlight;
    private volatile SessionErrorHub sessionErrors;

    /**
     * @param transport HTTP transport
     * @param serverUrl hosted API base URL
     * @param token     hosted account token, or blank for Free Music Pack
     * @param nanoTime  monotonic nanosecond clock
     */
    public HostedAccountStatusClient(
            RemoteHttpTransport transport, URI serverUrl, String token, LongSupplier nanoTime) {
        this(transport, serverUrl, token, nanoTime, Clock.systemUTC());
    }

    /**
     * @param transport HTTP transport
     * @param serverUrl hosted API base URL
     * @param token     hosted account token, or blank for Free Music Pack
     * @param nanoTime  monotonic nanosecond clock
     * @param wallClock wall clock for HTTP-date {@code Retry-After}
     */
    public HostedAccountStatusClient(
            RemoteHttpTransport transport,
            URI serverUrl,
            String token,
            LongSupplier nanoTime,
            Clock wallClock) {
        this.transport = Objects.requireNonNull(transport, "transport cannot be null");
        this.serverUrl = Objects.requireNonNull(serverUrl, "serverUrl cannot be null");
        this.token = token == null ? "" : token;
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime cannot be null");
        this.wallClock = Objects.requireNonNull(wallClock, "wallClock cannot be null");
        if (this.token.isBlank()) {
            this.snapshot = HostedAccountSnapshot.unauthenticated();
        }
    }

    /**
     * Current in-memory account snapshot.
     *
     * @return snapshot
     */
    public synchronized HostedAccountSnapshot snapshot() {
        return snapshot;
    }

    /**
     * True when a hosted account token is present.
     *
     * @return whether status calls send a bearer token
     */
    public boolean hasToken() {
        return !token.isBlank();
    }

    /**
     * Session-start status fetch. No token skips the network.
     *
     * @return snapshot future
     */
    public CompletableFuture<HostedAccountSnapshot> startSession() {
        synchronized (this) {
            started = true;
        }
        return refresh(true);
    }

    /**
     * Refreshes status when the 15 min window has elapsed.
     *
     * @return snapshot future
     */
    public CompletableFuture<HostedAccountSnapshot> refreshIfStale() {
        return refresh(false);
    }

    /**
     * Forces a status refresh, used after {@code 402}.
     *
     * @return snapshot future
     */
    public CompletableFuture<HostedAccountSnapshot> refreshAfterPaymentRequired() {
        return refresh(true);
    }

    /**
     * Game-session error memory for hosted auth and Library Pass notices.
     *
     * @param sessionErrors shared hub, or null to skip notices
     */
    public void setSessionErrors(SessionErrorHub sessionErrors) {
        this.sessionErrors = sessionErrors;
    }

    /**
     * Marks the session as an invalid token without another status call.
     */
    public synchronized void markInvalidToken() {
        snapshot = HostedAccountSnapshot.invalidToken();
        lastRefreshNanos = Long.valueOf(nanoTime.getAsLong());
        SessionErrorHub hub = sessionErrors;
        if (hub != null) {
            hub.markHostedSignInExpired();
        }
    }

    /**
     * Applies a generate {@code 402} clamp and status line.
     *
     * @param statusLine player-facing status
     */
    public synchronized void markPaymentRequired(String statusLine) {
        snapshot = snapshot.afterPaymentRequired(statusLine);
    }

    /**
     * Updates remaining credits from a generate success body.
     *
     * @param creditsRemaining credits remaining, may be null
     */
    public synchronized void updateCreditsRemaining(Integer creditsRemaining) {
        snapshot = snapshot.withCreditsRemaining(creditsRemaining);
    }

    /**
     * Resolves the catalog for the current account.
     *
     * Library Pass uses {@code catalog_url}. An expired signed URL re-fetches
     * account status once, then falls back to the Free Music Pack catalog.
     *
     * @param freePackCatalogUrl {@code connection.free_pack_catalog_url}
     * @return catalog future, empty when both sources fail
     */
    public CompletableFuture<Optional<CatalogV1>> fetchActiveCatalog(URI freePackCatalogUrl) {
        return refreshIfStale().thenComposeAsync(
                current -> fetchCatalogFor(current, freePackCatalogUrl, false),
                transport::execute);
    }

    private CompletableFuture<HostedAccountSnapshot> refresh(boolean force) {
        if (!hasToken()) {
            synchronized (this) {
                snapshot = HostedAccountSnapshot.unauthenticated();
            }
            return CompletableFuture.completedFuture(snapshot());
        }
        final long seq;
        final CompletableFuture<HostedAccountSnapshot> pending;
        synchronized (this) {
            if (inFlight != null) {
                return inFlight;
            }
            if (withinCooldown()) {
                return CompletableFuture.completedFuture(snapshot);
            }
            if (!force && started && withinRefreshWindow()) {
                return CompletableFuture.completedFuture(snapshot);
            }
            seq = ++refreshSeq;
            pending = new CompletableFuture<>();
            inFlight = pending;
        }
        RemoteRequest request = RemoteRequest.get(
                HostedUris.accountStatus(serverUrl), RemoteLimits.CATALOG_JSON_MAX_BYTES)
                .withBearerToken(token);
        transport.send(request).whenCompleteAsync(
                (response, error) -> completeRefresh(pending, seq, response, error),
                transport::execute);
        return pending;
    }

    private void completeRefresh(
            CompletableFuture<HostedAccountSnapshot> pending,
            long seq,
            RemoteResponse response,
            Throwable error) {
        HostedAccountSnapshot result = null;
        RuntimeException failure = null;
        try {
            result = finishStatus(seq, response, error);
        } catch (RuntimeException ex) {
            failure = ex;
        } finally {
            synchronized (this) {
                if (inFlight == pending) {
                    inFlight = null;
                }
            }
        }
        if (failure != null) {
            pending.completeExceptionally(failure);
            return;
        }
        pending.complete(result);
    }

    private HostedAccountSnapshot finishStatus(long seq, RemoteResponse response, Throwable error) {
        synchronized (this) {
            if (seq <= appliedSeq) {
                return snapshot;
            }
        }
        if (error != null || response == null) {
            LOGGER.debug("Hosted account status request failed: {}", SecretRedactor.redact(error));
            return snapshot();
        }
        int status = response.statusCode();
        if (status == 401) {
            HostedAccountSnapshot invalid = store(seq, HostedAccountSnapshot.invalidToken());
            SessionErrorHub hub = sessionErrors;
            if (hub != null) {
                hub.markHostedSignInExpired();
            }
            return invalid;
        }
        if (status == 503) {
            LOGGER.debug("Hosted account status returned HTTP {}", Integer.valueOf(status));
            recordServiceUnavailable(seq, response.retryAfter());
            return snapshot();
        }
        if (status < 200 || status >= 300) {
            LOGGER.debug("Hosted account status returned HTTP {}", Integer.valueOf(status));
            return snapshot();
        }
        try {
            String json = new String(response.body(), StandardCharsets.UTF_8);
            AccountStatusV1 parsed = ContractV1Codec.parseAccountStatus(json);
            return store(seq, HostedAccountSnapshot.fromStatus(parsed));
        } catch (RuntimeException ex) {
            LOGGER.debug("Hosted account status body was not usable");
            return snapshot();
        }
    }

    private CompletableFuture<Optional<CatalogV1>> fetchCatalogFor(
            HostedAccountSnapshot current, URI freePackCatalogUrl, boolean retriedStatus) {
        if (current.usesLibraryPassCatalog()) {
            URI catalogUri = HostedUris.parseAllowed(current.catalogUrl());
            if (catalogUri != null) {
                return fetchCatalog(catalogUri, true).thenComposeAsync(parsed -> {
                    if (parsed.isPresent()) {
                        return CompletableFuture.completedFuture(parsed);
                    }
                    if (!retriedStatus) {
                        return refresh(true).thenComposeAsync(
                                refreshed -> fetchCatalogFor(refreshed, freePackCatalogUrl, true),
                                transport::execute);
                    }
                    return fetchFreePack(freePackCatalogUrl);
                }, transport::execute);
            }
        }
        return fetchFreePack(freePackCatalogUrl);
    }

    private CompletableFuture<Optional<CatalogV1>> fetchFreePack(URI freePackCatalogUrl) {
        if (freePackCatalogUrl == null) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        return fetchCatalog(freePackCatalogUrl, false);
    }

    private CompletableFuture<Optional<CatalogV1>> fetchCatalog(URI catalogUri, boolean libraryPass) {
        RemoteRequest request = RemoteRequest.catalog(catalogUri);
        String bearer = libraryPass ? catalogBearerToken(catalogUri) : null;
        if (bearer != null) {
            request = request.withBearerToken(bearer);
        }
        return transport.send(request).handleAsync((response, error) -> {
            if (error != null || response == null) {
                return Optional.empty();
            }
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                return Optional.empty();
            }
            return CatalogParse.parse(response.body());
        }, transport::execute);
    }

    /**
     * Bearer token for a Library Pass {@code catalog_url} fetch, or null when
     * the request must stay unauthenticated. The CDN host never receives the
     * hosted account token.
     *
     * @param catalogUri catalog URL
     * @return token, or null
     */
    String catalogBearerToken(URI catalogUri) {
        if (!hasToken() || catalogUri == null) {
            return null;
        }
        String host = catalogUri.getHost();
        if (host != null && HostAllowlist.CDN_HOST.equals(AsciiText.lower(host))) {
            return null;
        }
        return token;
    }

    private synchronized HostedAccountSnapshot store(long seq, HostedAccountSnapshot next) {
        if (seq <= appliedSeq) {
            return snapshot;
        }
        HostedAccountSnapshot stored = next;
        if (snapshot.paymentRequired() && EffectiveGenerationClamp.mustClamp(next)) {
            stored = next.afterPaymentRequired(snapshot.statusLine());
        }
        snapshot = stored;
        appliedSeq = seq;
        lastRefreshNanos = Long.valueOf(nanoTime.getAsLong());
        started = true;
        statusFailures = 0;
        cooldownUntilNanos = null;
        SessionErrorHub hub = sessionErrors;
        if (hub != null) {
            hub.observeLibraryPass(stored.usesLibraryPassCatalog(), stored.tokenInvalid());
        }
        return snapshot;
    }

    private synchronized boolean withinRefreshWindow() {
        if (lastRefreshNanos == null) {
            return false;
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(nanoTime.getAsLong() - lastRefreshNanos.longValue());
        return elapsedMs >= 0L && elapsedMs < REFRESH_INTERVAL_MS;
    }

    private synchronized boolean withinCooldown() {
        if (cooldownUntilNanos == null) {
            return false;
        }
        return nanoTime.getAsLong() < cooldownUntilNanos.longValue();
    }

    private synchronized void recordServiceUnavailable(long seq, String retryAfter) {
        if (seq <= appliedSeq) {
            return;
        }
        appliedSeq = seq;
        statusFailures++;
        long backoffMs = backoffDelayMs(statusFailures);
        OptionalLong hintMs = HostedRetryAfter.validDelayMs(retryAfter, wallClock);
        long waitMs = hintMs.isPresent() ? Math.max(backoffMs, hintMs.getAsLong()) : backoffMs;
        cooldownUntilNanos = Long.valueOf(saturatingDeadlineNanos(nanoTime.getAsLong(), waitMs));
    }

    static long backoffDelayMs(int failures) {
        if (failures <= 0) {
            return 0L;
        }
        int index = Math.min(failures, STATUS_BACKOFF_MS.length) - 1;
        return STATUS_BACKOFF_MS[index];
    }

    static long saturatingDeadlineNanos(long nowNanos, long waitMs) {
        if (waitMs <= 0L) {
            return nowNanos;
        }
        long waitNanos = waitMs > Long.MAX_VALUE / 1_000_000L
                ? Long.MAX_VALUE
                : TimeUnit.MILLISECONDS.toNanos(waitMs);
        if (nowNanos > Long.MAX_VALUE - waitNanos) {
            return Long.MAX_VALUE;
        }
        return nowNanos + waitNanos;
    }
}
