package com.kerkfleet.aimbientmusic.remote.hosted;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.contract.v1.ContractV1Codec;
import com.kerkfleet.aimbientmusic.contract.v1.ErrorBodyV1;
import com.kerkfleet.aimbientmusic.contract.v1.GenerateRequestV1;
import com.kerkfleet.aimbientmusic.contract.v1.GenerateResponseV1;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.remote.RemoteBackoff;
import com.kerkfleet.aimbientmusic.remote.RemoteDownload;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteResponse;
import com.kerkfleet.aimbientmusic.remote.SecretRedactor;

/**
 * Hosted {@link GenerationPort} for {@code POST /v1/generate}.
 *
 * {@link #requestAsync(TrackRequest, String)} never blocks. Success writes the
 * {@code .ogg} permanently into {@code tracks/} with a fingerprint sidecar.
 * The generation request budget gate is a later issue; this port only honors
 * the in-memory account clamp, {@code Retry-After}, and {@code 503} backoff.
 */
public final class HostedGenerationPort implements GenerationPort, AutoCloseable {

    private static final Logger LOGGER = LogManager.getLogger(HostedGenerationPort.class);

    private final RemoteHttpTransport transport;
    private final URI serverUrl;
    private final String token;
    private final HostedAccountStatusClient accounts;
    private final HostedTrackStore store;
    private final LocalTrackLibrary library;
    private volatile HostedGeneratedIndex generatedIndex;
    private final LongSupplier nanoTime;
    private final Clock wallClock;
    private final RemoteBackoff backoff;
    private final Map<String, CompletableFuture<?>> inFlight = new ConcurrentHashMap<>();

    private volatile long retryAfterUntilNanos;
    private volatile boolean spendCapTripped;
    private volatile boolean closed;
    private volatile SessionErrorHub sessionErrors;
    private volatile Consumer<String> finishedListener = requestId -> {
    };

    /**
     * Production port using monotonic time and UTC wall clock.
     *
     * @param transport     HTTP transport
     * @param serverUrl     hosted API base URL
     * @param token         hosted account token, or blank
     * @param tracksDirectory {@code tracks/} directory
     * @param library       local library to reindex after a save
     */
    public HostedGenerationPort(
            RemoteHttpTransport transport,
            URI serverUrl,
            String token,
            Path tracksDirectory,
            LocalTrackLibrary library) {
        this(transport, serverUrl, token, tracksDirectory, library, System::nanoTime, Clock.systemUTC());
    }

    /**
     * Testable port with injected clocks.
     *
     * @param transport       HTTP transport
     * @param serverUrl       hosted API base URL
     * @param token           hosted account token, or blank
     * @param tracksDirectory {@code tracks/} directory
     * @param library         local library to reindex after a save
     * @param nanoTime        monotonic nanosecond clock
     * @param wallClock       wall clock for HTTP-date {@code Retry-After}
     */
    public HostedGenerationPort(
            RemoteHttpTransport transport,
            URI serverUrl,
            String token,
            Path tracksDirectory,
            LocalTrackLibrary library,
            LongSupplier nanoTime,
            Clock wallClock) {
        this.transport = Objects.requireNonNull(transport, "transport cannot be null");
        this.serverUrl = Objects.requireNonNull(serverUrl, "serverUrl cannot be null");
        this.token = token == null ? "" : token;
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime cannot be null");
        this.wallClock = Objects.requireNonNull(wallClock, "wallClock cannot be null");
        this.accounts = new HostedAccountStatusClient(
                transport, serverUrl, this.token, nanoTime, wallClock);
        this.store = new HostedTrackStore(tracksDirectory);
        this.library = library;
        this.backoff = new RemoteBackoff(nanoTime);
    }

    /**
     * Game-session error memory for hosted auth, credits, save, and unreachable notices.
     *
     * @param sessionErrors shared hub, or null to skip notices
     */
    public void setSessionErrors(SessionErrorHub sessionErrors) {
        this.sessionErrors = sessionErrors;
        accounts.setSessionErrors(sessionErrors);
        store.setSessionErrors(sessionErrors);
        HostedAccountSnapshot snapshot = accounts.snapshot();
        if (sessionErrors != null) {
            sessionErrors.observeLibraryPass(snapshot.usesLibraryPassCatalog(), snapshot.tokenInvalid());
        }
    }

    /**
     * Records generate-response ids after a successful save.
     *
     * @param generatedIndex origin index, or null to skip recording
     */
    public void setGeneratedIndex(HostedGeneratedIndex generatedIndex) {
        this.generatedIndex = generatedIndex;
    }

    /**
     * Account status client used by this port.
     *
     * @return account client
     */
    public HostedAccountStatusClient accounts() {
        return accounts;
    }

    /**
     * Session-start account status fetch.
     *
     * @return snapshot future
     */
    public CompletableFuture<HostedAccountSnapshot> startSession() {
        return accounts.startSession();
    }

    /**
     * Effective Generation Frequency after the in-memory hosted clamp.
     *
     * @param savedFrequency YAML Generation Frequency
     * @return clamped frequency
     */
    public int effectiveGenerationFrequency(int savedFrequency) {
        return EffectiveGenerationClamp.effectiveFrequency(savedFrequency, accounts.snapshot());
    }

    /**
     * Current player-facing hosted status line, or empty.
     *
     * @return status line
     */
    public String statusLine() {
        return accounts.snapshot().statusLine();
    }

    /**
     * True while a generate {@code 429} {@code Retry-After} window is active.
     *
     * @return whether hosted generation is currently rate limited
     */
    public boolean rateLimited() {
        if (closed) {
            return false;
        }
        long until = retryAfterUntilNanos;
        return until > 0L && nanoTime.getAsLong() < until;
    }

    /**
     * True after a generate {@code 402 spend_cap_reached} until a later status
     * refresh allows generation again.
     *
     * @return whether the hosted monthly spend cap is currently reached
     */
    public boolean spendCapReached() {
        if (closed || !spendCapTripped) {
            return false;
        }
        if (!EffectiveGenerationClamp.mustClamp(accounts.snapshot())) {
            spendCapTripped = false;
            return false;
        }
        return true;
    }

    /**
     * Listener invoked when a generate request finishes or is cancelled.
     * The budget gate uses this because it does not complete itself.
     *
     * @param finishedListener callback, or null to clear
     */
    public void setFinishedListener(Consumer<String> finishedListener) {
        this.finishedListener = finishedListener == null ? requestId -> {
        } : finishedListener;
    }

    @Override
    public GenerationAvailability availability() {
        if (closed || token.isBlank()) {
            return GenerationAvailability.UNAVAILABLE;
        }
        if (EffectiveGenerationClamp.mustClamp(accounts.snapshot())) {
            return GenerationAvailability.UNAVAILABLE;
        }
        return GenerationAvailability.AVAILABLE;
    }

    @Override
    public void requestAsync(TrackRequest request, String requestId) {
        if (closed || request == null || requestId == null || requestId.isBlank()) {
            notifyFinished(requestId);
            return;
        }
        if (availability() != GenerationAvailability.AVAILABLE) {
            notifyFinished(requestId);
            return;
        }
        if (!retryAllowed()) {
            notifyFinished(requestId);
            return;
        }
        String json = ContractV1Codec.writeGenerateRequest(GenerateRequestV1.fromTrackRequest(request));
        RemoteRequest generate = RemoteRequest.postJson(
                HostedUris.generate(serverUrl),
                json,
                token,
                true,
                RemoteLimits.CATALOG_JSON_MAX_BYTES);
        CompletableFuture<Void> completion = new CompletableFuture<>();
        inFlight.put(requestId, completion);
        AtomicReference<CompletableFuture<?>> http = new AtomicReference<>();
        completion.whenComplete((ignored, error) -> cancelHttp(completion, http));
        try {
            transport.execute(() -> startGenerate(requestId, completion, generate, http));
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not dispatch hosted generate for {}: {}", requestId, ex.getMessage());
            complete(requestId, completion);
        }
    }

    private void startGenerate(
            String requestId,
            CompletableFuture<Void> completion,
            RemoteRequest generate,
            AtomicReference<CompletableFuture<?>> http) {
        if (closed || completion.isCancelled()) {
            return;
        }
        CompletableFuture<RemoteResponse> sent = transport.send(generate);
        http.set(sent);
        if (completion.isCancelled()) {
            sent.cancel(true);
            return;
        }
        sent.whenComplete((response, error) -> finishGenerate(requestId, completion, response, error));
    }

    @Override
    public void cancel(String requestId) {
        if (requestId == null) {
            return;
        }
        CompletableFuture<?> future = inFlight.remove(requestId);
        if (future != null) {
            future.cancel(true);
        }
        notifyFinished(requestId);
    }

    /**
     * Waits for one in-flight generation. Tests use this after {@link #requestAsync}.
     *
     * @param requestId request id
     * @param timeout   timeout value
     * @param unit      timeout unit
     * @return true when the request finished in time
     */
    public boolean await(String requestId, long timeout, TimeUnit unit) {
        CompletableFuture<?> future = inFlight.get(requestId);
        if (future == null) {
            return true;
        }
        try {
            future.orTimeout(timeout, unit).join();
            return true;
        } catch (RuntimeException ex) {
            return future.isDone();
        }
    }

    @Override
    public void close() {
        closed = true;
        retryAfterUntilNanos = 0L;
        spendCapTripped = false;
        for (String requestId : inFlight.keySet().toArray(String[]::new)) {
            CompletableFuture<?> future = inFlight.remove(requestId);
            if (future != null) {
                future.cancel(true);
            }
            notifyFinished(requestId);
        }
        inFlight.clear();
    }

    private void finishGenerate(
            String requestId,
            CompletableFuture<Void> completion,
            RemoteResponse response,
            Throwable error) {
        if (closed || completion.isCancelled()) {
            complete(requestId, completion);
            return;
        }
        if (error != null || response == null) {
            LOGGER.debug("Hosted generate request failed: {}", SecretRedactor.redact(error));
            recordRetryableFailure();
            complete(requestId, completion);
            return;
        }
        int status = response.statusCode();
        if (status == 200 || status == 201) {
            handleSuccess(requestId, completion, response);
            return;
        }
        handleError(status, response);
        complete(requestId, completion);
    }

    private void handleSuccess(String requestId, CompletableFuture<Void> completion, RemoteResponse response) {
        GenerateResponseV1 parsed;
        try {
            parsed = ContractV1Codec.parseGenerateResponse(
                    new String(response.body(), StandardCharsets.UTF_8));
        } catch (RuntimeException ex) {
            LOGGER.debug("Hosted generate response was not usable");
            complete(requestId, completion);
            return;
        }
        accounts.updateCreditsRemaining(parsed.creditsRemaining());
        backoff.reset();
        URI downloadUri = HostedUris.parseAllowed(parsed.downloadUrl());
        Path destination = store.audioFile(parsed.trackId());
        String expected = parsed.sha256();
        if (downloadUri == null || destination == null || expected == null || expected.isBlank()) {
            LOGGER.debug("Hosted generate response was missing a usable download or SHA-256");
            complete(requestId, completion);
            return;
        }
        if (!store.writable()) {
            complete(requestId, completion);
            return;
        }
        AtomicReference<CompletableFuture<?>> http = new AtomicReference<>();
        completion.whenComplete((ignored, error) -> cancelHttp(completion, http));
        try {
            transport.execute(() -> startDownload(
                    requestId, completion, parsed, downloadUri, destination, expected, http));
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not dispatch hosted generate download for {}: {}",
                    requestId, ex.getMessage());
            complete(requestId, completion);
        }
    }

    private void startDownload(
            String requestId,
            CompletableFuture<Void> completion,
            GenerateResponseV1 parsed,
            URI downloadUri,
            Path destination,
            String expected,
            AtomicReference<CompletableFuture<?>> http) {
        if (closed || completion.isCancelled()) {
            return;
        }
        CompletableFuture<RemoteDownload> download =
                transport.download(RemoteRequest.audio(downloadUri, expected), destination);
        http.set(download);
        if (completion.isCancelled()) {
            download.cancel(true);
            return;
        }
        download.whenComplete((result, error) -> finishDownload(
                requestId, completion, parsed, destination, error));
    }

    private static void cancelHttp(
            CompletableFuture<Void> completion, AtomicReference<CompletableFuture<?>> http) {
        if (!completion.isCancelled()) {
            return;
        }
        CompletableFuture<?> started = http.get();
        if (started != null) {
            started.cancel(true);
        }
    }

    private void finishDownload(
            String requestId,
            CompletableFuture<Void> completion,
            GenerateResponseV1 parsed,
            Path destination,
            Throwable error) {
        try {
            if (completion.isCancelled()) {
                deleteQuietly(destination);
                return;
            }
            if (error != null) {
                LOGGER.debug("Hosted generate download failed: {}", SecretRedactor.redact(error));
                deleteQuietly(destination);
                return;
            }
            if (!HostedTrackStore.looksLikeOgg(destination)) {
                LOGGER.debug("Hosted generate download was not Ogg Vorbis");
                deleteQuietly(destination);
                return;
            }
            if (store.persistSidecar(destination, parsed.fingerprint())) {
                HostedGeneratedIndex index = generatedIndex;
                if (index != null) {
                    index.record(parsed.trackId());
                }
                if (library != null) {
                    library.scanNow();
                }
            }
        } finally {
            complete(requestId, completion);
        }
    }

    private void complete(String requestId, CompletableFuture<Void> completion) {
        inFlight.remove(requestId, completion);
        completion.complete(null);
        notifyFinished(requestId);
    }

    private void notifyFinished(String requestId) {
        if (requestId == null || requestId.isBlank()) {
            return;
        }
        try {
            finishedListener.accept(requestId);
        } catch (RuntimeException ex) {
            LOGGER.debug("Hosted generation finished listener failed: {}", ex.getMessage());
        }
    }

    private void handleError(int status, RemoteResponse response) {
        ErrorBodyV1 error = parseError(response);
        String code = error == null ? "" : error.error();
        if (status == 401) {
            accounts.markInvalidToken();
            return;
        }
        if (status == 402) {
            String line = "spend_cap_reached".equals(code) ? "spend cap reached" : "insufficient credits";
            if ("spend_cap_reached".equals(code)) {
                spendCapTripped = true;
            } else {
                SessionErrorHub hub = sessionErrors;
                if (hub != null) {
                    hub.markHostedCreditsExhausted();
                }
            }
            accounts.markPaymentRequired(line);
            accounts.refreshAfterPaymentRequired();
            return;
        }
        if (status == 429) {
            long delayMs = HostedRetryAfter.delayMs(response.retryAfter(), wallClock);
            retryAfterUntilNanos = nanoTime.getAsLong() + TimeUnit.MILLISECONDS.toNanos(delayMs);
            return;
        }
        if (status == 503) {
            recordRetryableFailure();
            return;
        }
        LOGGER.debug("Hosted generate returned HTTP {}", Integer.valueOf(status));
        recordRetryableFailure();
    }

    private void recordRetryableFailure() {
        boolean retriesAlreadyUsed = backoff.currentDelayMs() > 0L;
        backoff.recordFailure();
        if (!retriesAlreadyUsed) {
            return;
        }
        SessionErrorHub hub = sessionErrors;
        if (hub != null) {
            hub.markHostedUnreachable();
        }
    }

    private boolean retryAllowed() {
        long now = nanoTime.getAsLong();
        if (retryAfterUntilNanos > 0L && now < retryAfterUntilNanos) {
            return false;
        }
        return backoff.isReady();
    }

    private static ErrorBodyV1 parseError(RemoteResponse response) {
        try {
            return ContractV1Codec.parseError(new String(response.body(), StandardCharsets.UTF_8));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (java.io.IOException ex) {
            LOGGER.debug("Could not delete failed generated download");
        }
    }
}
