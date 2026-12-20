package com.kerkfleet.aimbientmusic.remote.stability;

import java.net.URI;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.prompt.ContextPromptBuilder;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteResponse;
import com.kerkfleet.aimbientmusic.remote.SecretRedactor;

/**
 * BYOK {@link GenerationPort} that calls Stability text-to-audio and saves WAV.
 *
 * {@link #requestAsync(TrackRequest, String)} never blocks. Success writes the
 * {@code .wav} permanently into {@code tracks/} with a fingerprint sidecar.
 * Audio and metadata are sent only to the configured Stability URI.
 */
public final class StabilityGenerationPort implements GenerationPort, AutoCloseable {

    private static final Logger LOGGER = LogManager.getLogger(StabilityGenerationPort.class);

    private final RemoteHttpTransport transport;
    private final URI endpoint;
    private final String apiKey;
    private final StabilityTrackStore store;
    private final LocalTrackLibrary library;
    private final Map<String, CompletableFuture<?>> inFlight = new ConcurrentHashMap<>();

    private volatile boolean sessionUnavailable;
    private volatile boolean closed;
    private volatile Consumer<String> finishedListener = requestId -> {
    };

    /**
     * Production port.
     *
     * @param transport       AIM-21 HTTP transport
     * @param stabilityBase   Stability API origin or full text-to-audio URL
     * @param apiKey          player Stability key, or blank
     * @param tracksDirectory {@code tracks/} directory
     * @param library         local library to reindex after a save
     */
    public StabilityGenerationPort(
            RemoteHttpTransport transport,
            URI stabilityBase,
            String apiKey,
            Path tracksDirectory,
            LocalTrackLibrary library) {
        this.transport = Objects.requireNonNull(transport, "transport cannot be null");
        this.endpoint = StabilityUris.textToAudio(Objects.requireNonNull(stabilityBase, "stabilityBase"));
        this.apiKey = apiKey == null ? "" : apiKey;
        this.store = new StabilityTrackStore(tracksDirectory);
        this.library = library;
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
        if (closed || apiKey.isBlank() || sessionUnavailable) {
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
        String prompt = ContextPromptBuilder.build(request);
        int duration = durationSeconds(request.lengthBucket());
        StabilityMultipart multipart = StabilityMultipart.of(
                StabilityMultipart.textToAudioFields(prompt, duration));
        RemoteRequest generate = RemoteRequest.postMultipart(
                endpoint,
                multipart.body(),
                multipart.contentType(),
                "audio/*",
                apiKey,
                true,
                RemoteLimits.AUDIO_MAX_BYTES);
        CompletableFuture<Void> completion = new CompletableFuture<>();
        inFlight.put(requestId, completion);
        AtomicReference<CompletableFuture<?>> http = new AtomicReference<>();
        completion.whenComplete((ignored, error) -> {
            if (completion.isCancelled()) {
                CompletableFuture<?> sent = http.get();
                if (sent != null) {
                    sent.cancel(true);
                }
            }
        });
        try {
            transport.execute(() -> startGenerate(requestId, completion, request, generate, http));
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not dispatch Stability generate for {}: {}", requestId, ex.getMessage());
            complete(requestId, completion);
        }
    }

    private void startGenerate(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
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
        sent.whenComplete((response, error) -> finishGenerate(
                requestId, completion, request, response, error));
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
        for (String requestId : inFlight.keySet().toArray(String[]::new)) {
            CompletableFuture<?> future = inFlight.remove(requestId);
            if (future != null) {
                future.cancel(true);
            }
            notifyFinished(requestId);
        }
        inFlight.clear();
    }

    static int durationSeconds(TrackLengthBucket bucket) {
        if (bucket == TrackLengthBucket.SHORT) {
            return 60;
        }
        if (bucket == TrackLengthBucket.LONG) {
            return 180;
        }
        return 120;
    }

    private void finishGenerate(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
            RemoteResponse response,
            Throwable error) {
        try {
            if (closed || completion.isCancelled()) {
                return;
            }
            if (error != null || response == null) {
                LOGGER.debug("Stability generate request failed: {}", SecretRedactor.redact(error));
                return;
            }
            int status = response.statusCode();
            if (status == 401 || status == 403 || status == 402) {
                sessionUnavailable = true;
                LOGGER.debug("Stability BYOK generation is unavailable for this session");
                return;
            }
            if (status < 200 || status >= 300) {
                LOGGER.debug("Stability generate returned HTTP {}", Integer.valueOf(status));
                return;
            }
            Path saved = store.persist(response.body(), request.context());
            if (saved != null && library != null) {
                library.scanNow();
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
            LOGGER.debug("Stability generation finished listener failed: {}", ex.getMessage());
        }
    }
}
