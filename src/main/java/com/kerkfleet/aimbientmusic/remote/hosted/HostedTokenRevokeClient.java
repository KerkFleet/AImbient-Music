package com.kerkfleet.aimbientmusic.remote.hosted;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteResponse;
import com.kerkfleet.aimbientmusic.remote.SecretRedactor;

/**
 * Best-effort hosted token revoke. HTTP stays on {@link RemoteHttpTransport}.
 * Success, 401, 5xx, timeout, and connection failure all complete normally so
 * the caller can always clear the local token. Logs never include the bearer.
 */
public final class HostedTokenRevokeClient {

    static final Duration DEFAULT_TIMEOUT = RemoteLimits.REQUEST_TIMEOUT;

    private static final Logger LOGGER = LogManager.getLogger(HostedTokenRevokeClient.class);
    private static final int JSON_MAX_BYTES = RemoteLimits.CATALOG_JSON_MAX_BYTES;

    private final RemoteHttpTransport transport;
    private final URI serverUrl;
    private final Duration requestTimeout;

    /**
     * @param transport HTTP transport
     * @param serverUrl hosted API base URL
     */
    public HostedTokenRevokeClient(RemoteHttpTransport transport, URI serverUrl) {
        this(transport, serverUrl, DEFAULT_TIMEOUT);
    }

    /**
     * @param transport HTTP transport
     * @param serverUrl hosted API base URL
     * @param requestTimeout revoke timeout, or null for the 15 s default
     */
    public HostedTokenRevokeClient(
            RemoteHttpTransport transport, URI serverUrl, Duration requestTimeout) {
        this.transport = Objects.requireNonNull(transport, "transport cannot be null");
        this.serverUrl = Objects.requireNonNull(serverUrl, "serverUrl cannot be null");
        this.requestTimeout = requestTimeout == null ? DEFAULT_TIMEOUT : requestTimeout;
    }

    /**
     * Production revoke timeout.
     *
     * @return 15 second request timeout
     */
    public static Duration defaultTimeout() {
        return DEFAULT_TIMEOUT;
    }

    /**
     * Sends {@code POST /v1/auth/token/revoke} with the current bearer.
     * Completes after the response, timeout, or connection failure.
     *
     * @param bearerToken current hosted account token
     * @return future completed when the best-effort call finishes
     */
    public CompletableFuture<Void> revoke(String bearerToken) {
        if (bearerToken == null || bearerToken.isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        RemoteRequest request = RemoteRequest.postJson(
                HostedUris.tokenRevoke(serverUrl), "", bearerToken, false, JSON_MAX_BYTES)
                .withTimeout(requestTimeout);
        return transport.send(request).handle(this::finishRevoke);
    }

    private Void finishRevoke(RemoteResponse response, Throwable error) {
        if (error != null || response == null) {
            LOGGER.debug("Hosted token revoke failed: {}", SecretRedactor.redact(error));
            return null;
        }
        LOGGER.debug("Hosted token revoke HTTP {}", Integer.valueOf(response.statusCode()));
        return null;
    }
}
