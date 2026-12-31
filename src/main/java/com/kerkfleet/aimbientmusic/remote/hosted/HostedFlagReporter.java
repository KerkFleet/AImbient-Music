package com.kerkfleet.aimbientmusic.remote.hosted;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.ConnectionMode;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteResponse;
import com.kerkfleet.aimbientmusic.remote.SecretRedactor;

/**
 * Best-effort hosted flag report after a local Flag &amp; Skip.
 *
 * HTTP stays on {@link RemoteHttpTransport}. One attempt, no retry. Logs never
 * include the bearer token. Local flag and skip do not wait on this call.
 */
public final class HostedFlagReporter {

    private static final Logger LOGGER = LogManager.getLogger(HostedFlagReporter.class);
    private static final int JSON_MAX_BYTES = RemoteLimits.CATALOG_JSON_MAX_BYTES;

    private final RemoteHttpTransport transport;
    private final Duration requestTimeout;
    private final HostedGeneratedIndex generated;
    private final Supplier<ConnectionMode> mode;
    private final Supplier<String> token;
    private final Supplier<URI> serverUrl;
    private final OriginProbe origin;
    private final Set<String> reportedThisSession = ConcurrentHashMap.newKeySet();
    private final AtomicInteger inFlight = new AtomicInteger();

    /**
     * @param transport HTTP transport
     * @param generated hosted-generated origin index
     * @param mode      current connection mode
     * @param token     saved hosted account token
     * @param serverUrl hosted API base URL
     * @param origin    catalog/cache/local origin probe
     */
    public HostedFlagReporter(
            RemoteHttpTransport transport,
            HostedGeneratedIndex generated,
            Supplier<ConnectionMode> mode,
            Supplier<String> token,
            Supplier<URI> serverUrl,
            OriginProbe origin) {
        this(transport, generated, mode, token, serverUrl, origin, RemoteLimits.REQUEST_TIMEOUT);
    }

    /**
     * Test constructor with a custom request timeout.
     *
     * @param transport HTTP transport
     * @param generated hosted-generated origin index
     * @param mode      current connection mode
     * @param token     saved hosted account token
     * @param serverUrl hosted API base URL
     * @param origin    catalog/cache/local origin probe
     * @param requestTimeout flag POST timeout
     */
    public HostedFlagReporter(
            RemoteHttpTransport transport,
            HostedGeneratedIndex generated,
            Supplier<ConnectionMode> mode,
            Supplier<String> token,
            Supplier<URI> serverUrl,
            OriginProbe origin,
            Duration requestTimeout) {
        this.transport = transport;
        this.generated = Objects.requireNonNull(generated, "generated");
        this.mode = Objects.requireNonNull(mode, "mode");
        this.token = Objects.requireNonNull(token, "token");
        this.serverUrl = Objects.requireNonNull(serverUrl, "serverUrl");
        this.origin = Objects.requireNonNull(origin, "origin");
        this.requestTimeout = requestTimeout == null ? RemoteLimits.REQUEST_TIMEOUT : requestTimeout;
    }

    /**
     * Clears the per-session report set. Call on session end.
     */
    public void endSession() {
        reportedThisSession.clear();
    }

    /**
     * Queues one report when the flagged track is eligible. Returns immediately.
     *
     * @param trackId flagged library track id
     */
    public void reportAfterLocalFlag(String trackId) {
        if (transport == null) {
            return;
        }
        String flaggedId = trackId == null ? "" : trackId.trim();
        String id = HostedGeneratedIndex.canonicalUuid(flaggedId);
        if (id == null) {
            return;
        }
        inFlight.incrementAndGet();
        try {
            transport.execute(() -> considerAndSend(flaggedId, id));
        } catch (RuntimeException ex) {
            inFlight.decrementAndGet();
            LOGGER.debug("Hosted flag report was not sent: {}", SecretRedactor.redact(ex.getMessage()));
        }
    }

    /**
     * True when no report is queued or in flight.
     *
     * @return idle state
     */
    public boolean idle() {
        return inFlight.get() == 0;
    }

    private void considerAndSend(String flaggedId, String id) {
        try {
            generated.loadIfNeeded();
            if (!eligible(flaggedId, id) || !reportedThisSession.add(id)) {
                inFlight.decrementAndGet();
                return;
            }
            sendOnce(id);
        } catch (RuntimeException ex) {
            LOGGER.debug("Hosted flag report failed: {}", SecretRedactor.redact(ex.getMessage()));
            inFlight.decrementAndGet();
        }
    }

    boolean eligible(String flaggedId, String canonicalId) {
        if (mode.get() != ConnectionMode.HOSTED) {
            return false;
        }
        String bearer = token.get();
        if (bearer == null || bearer.isBlank()) {
            return false;
        }
        URI base = serverUrl.get();
        if (base == null) {
            return false;
        }
        if (!generated.contains(canonicalId)) {
            return false;
        }
        if (!origin.savedInTracks(flaggedId) && !origin.savedInTracks(canonicalId)) {
            return false;
        }
        return !origin.catalogOrCacheOwns(flaggedId) && !origin.catalogOrCacheOwns(canonicalId);
    }

    private void sendOnce(String trackId) {
        try {
            String bearer = token.get();
            URI base = serverUrl.get();
            if (bearer == null || bearer.isBlank() || base == null) {
                inFlight.decrementAndGet();
                return;
            }
            RemoteRequest request = RemoteRequest.postJson(
                    HostedUris.flag(base, trackId), "", bearer, false, JSON_MAX_BYTES)
                    .withTimeout(requestTimeout);
            transport.send(request).whenComplete(this::finish);
        } catch (RuntimeException ex) {
            LOGGER.debug("Hosted flag report failed: {}", SecretRedactor.redact(ex.getMessage()));
            inFlight.decrementAndGet();
        }
    }

    private void finish(RemoteResponse response, Throwable error) {
        try {
            if (error != null || response == null) {
                LOGGER.debug("Hosted flag report failed: {}", SecretRedactor.redact(error));
                return;
            }
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                LOGGER.debug("Hosted flag report HTTP {}", Integer.valueOf(status));
            }
        } finally {
            inFlight.decrementAndGet();
        }
    }

    /**
     * Origin checks that UUID shape alone cannot answer.
     */
    public interface OriginProbe {
        /**
         * True when {@code trackId} is a file in {@code tracks/}.
         *
         * @param trackId library track id
         * @return local tracks ownership
         */
        boolean savedInTracks(String trackId);

        /**
         * True when the id is a catalog, free-pack cache, or session-cache track.
         *
         * @param trackId library track id
         * @return catalog or cache origin
         */
        boolean catalogOrCacheOwns(String trackId);
    }
}
