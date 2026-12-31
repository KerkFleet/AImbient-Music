package com.kerkfleet.aimbientmusic.remote.stability;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.contract.v1.ContractJson;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.prompt.ContextPromptBuilder;
import com.kerkfleet.aimbientmusic.remote.RemoteFileBody;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteResponse;
import com.kerkfleet.aimbientmusic.remote.SecretRedactor;
import com.kerkfleet.aimbientmusic.remote.llm.LlmDirector;

/**
 * BYOK {@link GenerationPort} that calls Stability text-to-audio and saves WAV.
 *
 * The default model posts to Stable Audio 3, expects HTTP 202 with an id, and
 * polls until HTTP 200 audio bytes. Stable Audio 2.5, when configured, keeps
 * the synchronous text-to-audio response. {@link #requestAsync(TrackRequest, String)}
 * never blocks. Poll waits run on the remote executor. Success writes the
 * {@code .wav} once into {@code tracks/} with a fingerprint sidecar.
 * Audio and metadata are sent only to the configured Stability URI.
 * When {@code music_system.debug.enable_logging} is true, each outgoing
 * generation request is logged at debug level with duration, model, and the
 * resolved prompt. That line is passed through {@link SecretRedactor}.
 * API keys and request headers are not logged.
 * After two consecutive failed generations, BYOK pauses for the rest of the
 * session. HTTP 401, 402, and 403 still pause immediately. {@link #paused()}
 * is a read-only session flag for a later notice.
 */
public final class StabilityGenerationPort implements GenerationPort, AutoCloseable {

    private static final Logger LOGGER = LogManager.getLogger(StabilityGenerationPort.class);

    /** Bound for the whole Stable Audio 3 poll loop, measured on the poll clock. */
    static final long POLL_TIMEOUT_MILLIS = 180_000L;

    /** First wait after an in-progress poll. The first poll itself is immediate. */
    static final long POLL_INITIAL_BACKOFF_MILLIS = 1_000L;

    /** Cap for the doubled poll backoff. */
    static final long POLL_MAX_BACKOFF_MILLIS = 8_000L;

    /** Consecutive failed generations that pause BYOK for the rest of the session. */
    static final int CONSECUTIVE_FAILURE_PAUSE = 2;

    /** Stable Audio 2.5 generated-target ceiling in whole seconds. */
    static final int STABLE_AUDIO_2_5_MAX_DURATION_SEC = 180;

    private final RemoteHttpTransport transport;
    private final URI stabilityBase;
    private final URI endpoint;
    private final String model;
    private final boolean async;
    private final String apiKey;
    private final StabilityTrackStore store;
    private final LocalTrackLibrary library;
    private final LlmDirector llmDirector;
    private final IConfigurationManager configuration;
    private final StabilityPollClock pollClock;
    private final long pollTimeoutMillis;
    private final Random random;
    private final Map<String, CompletableFuture<?>> inFlight = new ConcurrentHashMap<>();
    private final Map<String, Thread> pollThreads = new ConcurrentHashMap<>();
    private final Map<String, TrackLengthBucket> recordedBuckets = new ConcurrentHashMap<>();

    private final AtomicInteger consecutiveFailures = new AtomicInteger();
    private volatile boolean sessionUnavailable;
    private volatile boolean closed;
    private volatile SessionErrorHub sessionErrors;
    private volatile Consumer<String> finishedListener = requestId -> {
    };

    /**
     * Production port. Uses Stable Audio 3.
     *
     * @param transport       HTTP transport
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
        this(transport, stabilityBase, apiKey, tracksDirectory, library, null);
    }

    /**
     * Production port with an optional LLM director. Uses Stable Audio 3.
     *
     * @param transport       HTTP transport
     * @param stabilityBase   Stability API origin or full text-to-audio URL
     * @param apiKey          player Stability key, or blank
     * @param tracksDirectory {@code tracks/} directory
     * @param library         local library to reindex after a save
     * @param llmDirector     optional director, or null to use the cleaned builder
     */
    public StabilityGenerationPort(
            RemoteHttpTransport transport,
            URI stabilityBase,
            String apiKey,
            Path tracksDirectory,
            LocalTrackLibrary library,
            LlmDirector llmDirector) {
        this(transport, stabilityBase, apiKey, tracksDirectory, library, llmDirector,
                StabilityUris.MODEL_STABLE_AUDIO_3);
    }

    /**
     * Production port for a configured model.
     *
     * {@link StabilityUris#MODEL_STABLE_AUDIO_2_5} keeps the synchronous call.
     * Any other value uses Stable Audio 3.
     *
     * @param transport       HTTP transport
     * @param stabilityBase   Stability API origin or full text-to-audio URL
     * @param apiKey          player Stability key, or blank
     * @param tracksDirectory {@code tracks/} directory
     * @param library         local library to reindex after a save
     * @param llmDirector     optional director, or null to use the cleaned builder
     * @param stabilityModel  configured model id
     */
    public StabilityGenerationPort(
            RemoteHttpTransport transport,
            URI stabilityBase,
            String apiKey,
            Path tracksDirectory,
            LocalTrackLibrary library,
            LlmDirector llmDirector,
            String stabilityModel) {
        this(transport, stabilityBase, apiKey, tracksDirectory, library, llmDirector, stabilityModel,
                SystemStabilityPollClock.INSTANCE, POLL_TIMEOUT_MILLIS, null);
    }

    /**
     * Production port for a configured model that reads debug logging from configuration.
     *
     * {@link StabilityUris#MODEL_STABLE_AUDIO_2_5} keeps the synchronous call.
     * Any other value uses Stable Audio 3. Prompt logging follows
     * {@code music_system.debug.enable_logging}.
     *
     * @param transport       HTTP transport
     * @param stabilityBase   Stability API origin or full text-to-audio URL
     * @param apiKey          player Stability key, or blank
     * @param tracksDirectory {@code tracks/} directory
     * @param library         local library to reindex after a save
     * @param llmDirector     optional director, or null to use the cleaned builder
     * @param stabilityModel  configured model id
     * @param configuration   configuration manager, or null to leave prompt logging off
     */
    public StabilityGenerationPort(
            RemoteHttpTransport transport,
            URI stabilityBase,
            String apiKey,
            Path tracksDirectory,
            LocalTrackLibrary library,
            LlmDirector llmDirector,
            String stabilityModel,
            IConfigurationManager configuration) {
        this(transport, stabilityBase, apiKey, tracksDirectory, library, llmDirector, stabilityModel,
                SystemStabilityPollClock.INSTANCE, POLL_TIMEOUT_MILLIS, configuration);
    }

    /**
     * Port with an injected poll clock. Tests advance the clock instead of waiting.
     *
     * @param transport          HTTP transport
     * @param stabilityBase      Stability API origin or full text-to-audio URL
     * @param apiKey             player Stability key, or blank
     * @param tracksDirectory    {@code tracks/} directory
     * @param library            local library to reindex after a save
     * @param llmDirector        optional director, or null
     * @param stabilityModel     configured model id
     * @param pollClock          poll clock
     * @param pollTimeoutMillis  bound for the poll loop
     * @param configuration      configuration manager, or null to leave prompt logging off
     */
    StabilityGenerationPort(
            RemoteHttpTransport transport,
            URI stabilityBase,
            String apiKey,
            Path tracksDirectory,
            LocalTrackLibrary library,
            LlmDirector llmDirector,
            String stabilityModel,
            StabilityPollClock pollClock,
            long pollTimeoutMillis,
            IConfigurationManager configuration) {
        this(
                transport,
                stabilityBase,
                apiKey,
                tracksDirectory,
                library,
                llmDirector,
                stabilityModel,
                pollClock,
                pollTimeoutMillis,
                configuration,
                new Random());
    }

    /**
     * Port with an injected poll clock and duration RNG. Tests use a fixed seed.
     *
     * @param transport          HTTP transport
     * @param stabilityBase      Stability API origin or full text-to-audio URL
     * @param apiKey             player Stability key, or blank
     * @param tracksDirectory    {@code tracks/} directory
     * @param library            local library to reindex after a save
     * @param llmDirector        optional director, or null
     * @param stabilityModel     configured model id
     * @param pollClock          poll clock
     * @param pollTimeoutMillis  bound for the poll loop
     * @param configuration      configuration manager, or null to leave prompt logging off
     * @param random             duration draw source
     */
    StabilityGenerationPort(
            RemoteHttpTransport transport,
            URI stabilityBase,
            String apiKey,
            Path tracksDirectory,
            LocalTrackLibrary library,
            LlmDirector llmDirector,
            String stabilityModel,
            StabilityPollClock pollClock,
            long pollTimeoutMillis,
            IConfigurationManager configuration,
            Random random) {
        this.transport = Objects.requireNonNull(transport, "transport cannot be null");
        this.stabilityBase = Objects.requireNonNull(stabilityBase, "stabilityBase");
        this.model = canonicalModel(stabilityModel);
        this.async = !StabilityUris.MODEL_STABLE_AUDIO_2_5.equals(this.model);
        this.endpoint = StabilityUris.textToAudio(this.stabilityBase, this.model);
        this.apiKey = apiKey == null ? "" : apiKey;
        this.store = new StabilityTrackStore(tracksDirectory);
        this.library = library;
        this.llmDirector = llmDirector;
        this.configuration = configuration;
        this.pollClock = pollClock == null ? SystemStabilityPollClock.INSTANCE : pollClock;
        this.pollTimeoutMillis = pollTimeoutMillis > 0L ? pollTimeoutMillis : POLL_TIMEOUT_MILLIS;
        this.random = random == null ? new Random() : random;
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

    /**
     * Game-session error memory. Auth and credit failures raise notices here.
     *
     * @param sessionErrors shared hub, or null to skip notices
     */
    public void setSessionErrors(SessionErrorHub sessionErrors) {
        this.sessionErrors = sessionErrors;
        store.setSessionErrors(sessionErrors);
        if (sessionErrors != null && sessionErrors.stabilitySessionBlocked()) {
            sessionUnavailable = true;
        }
    }

    @Override
    public GenerationAvailability availability() {
        if (closed || apiKey.isBlank() || sessionUnavailable) {
            return GenerationAvailability.UNAVAILABLE;
        }
        SessionErrorHub hub = sessionErrors;
        if (hub != null && hub.stabilitySessionBlocked()) {
            return GenerationAvailability.UNAVAILABLE;
        }
        return GenerationAvailability.AVAILABLE;
    }

    /**
     * True when BYOK generation is paused for the rest of this session.
     *
     * @return paused flag
     */
    public boolean paused() {
        return sessionUnavailable;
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
            transport.execute(() -> resolvePromptThenGenerate(
                    requestId, completion, request, http));
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not dispatch Stability generate for {}: {}", requestId, ex.getMessage());
            recordFailure();
            complete(requestId, completion);
        }
    }

    private void resolvePromptThenGenerate(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
            AtomicReference<CompletableFuture<?>> http) {
        if (closed || completion.isCancelled()) {
            return;
        }
        if (llmDirector == null || !llmDirector.enabled()) {
            startGenerate(requestId, completion, request, ContextPromptBuilder.build(request), http);
            return;
        }
        CompletableFuture<String> promptFuture = llmDirector.resolve(request);
        http.set(promptFuture);
        if (completion.isCancelled()) {
            promptFuture.cancel(true);
            return;
        }
        promptFuture.whenComplete((prompt, error) -> {
            if (closed || completion.isCancelled()) {
                return;
            }
            String resolved = prompt == null || prompt.isBlank()
                    ? ContextPromptBuilder.build(request)
                    : prompt;
            startGenerate(requestId, completion, request, resolved, http);
        });
    }

    private void startGenerate(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
            String prompt,
            AtomicReference<CompletableFuture<?>> http) {
        if (closed || completion.isCancelled()) {
            return;
        }
        DurationTarget target = durationTarget(request.lengthBucket(), random, model);
        recordedBuckets.put(requestId, target.recordedBucket());
        int duration = target.durationSeconds();
        logOutgoingRequest(duration, prompt);
        StabilityMultipart multipart = StabilityMultipart.of(
                StabilityMultipart.textToAudioFields(prompt, duration, model));
        int maxBytes = async ? RemoteLimits.LLM_JSON_MAX_BYTES : RemoteLimits.AUDIO_MAX_BYTES;
        RemoteRequest generate = RemoteRequest.postMultipart(
                endpoint,
                multipart.body(),
                multipart.contentType(),
                "audio/*",
                apiKey,
                true,
                maxBytes);
        if (async) {
            CompletableFuture<RemoteResponse> sent = transport.send(generate);
            http.set(sent);
            if (completion.isCancelled()) {
                sent.cancel(true);
                return;
            }
            sent.whenComplete((response, error) -> finishGenerate(
                    requestId, completion, request, http, response, error));
            return;
        }
        Path temp = store.incomingTempFile();
        if (temp == null) {
            recordFailure();
            complete(requestId, completion);
            return;
        }
        CompletableFuture<RemoteFileBody> sent = transport.sendToFile(generate, temp);
        http.set(sent);
        if (completion.isCancelled()) {
            sent.cancel(true);
            deleteQuietly(temp);
            return;
        }
        sent.whenComplete((response, error) -> finishGenerateFile(
                requestId, completion, request, temp, response, error));
    }

    @Override
    public void cancel(String requestId) {
        if (requestId == null) {
            return;
        }
        interruptPoll(requestId);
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
        for (Thread sleeping : pollThreads.values().toArray(Thread[]::new)) {
            sleeping.interrupt();
        }
        pollThreads.clear();
        for (String requestId : inFlight.keySet().toArray(String[]::new)) {
            CompletableFuture<?> future = inFlight.remove(requestId);
            if (future != null) {
                future.cancel(true);
            }
            notifyFinished(requestId);
        }
        inFlight.clear();
    }

    private static boolean exceededSizeCap(Throwable error) {
        Throwable current = error;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.toLowerCase(Locale.ROOT).contains("exceeded size cap")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    static int durationSeconds(TrackLengthBucket bucket) {
        return durationTarget(bucket, new Random(), StabilityUris.MODEL_STABLE_AUDIO_3).durationSeconds();
    }

    static DurationTarget durationTarget(TrackLengthBucket bucket, Random random, String model) {
        TrackLengthBucket resolved = bucket == null ? TrackLengthBucket.MEDIUM : bucket;
        Random rng = random == null ? new Random() : random;
        int drawn = drawDurationSeconds(resolved, rng);
        int clamped = clampDurationForModel(drawn, model);
        TrackLengthBucket recorded = bucketForDurationSeconds(clamped);
        return new DurationTarget(clamped, recorded);
    }

    static int drawDurationSeconds(TrackLengthBucket bucket, Random random) {
        int low = bucket.drawMinSeconds();
        int high = bucket.drawMaxSeconds();
        return low + random.nextInt(high - low + 1);
    }

    static int clampDurationForModel(int durationSeconds, String model) {
        if (StabilityUris.MODEL_STABLE_AUDIO_2_5.equals(canonicalModel(model))) {
            return Math.min(durationSeconds, STABLE_AUDIO_2_5_MAX_DURATION_SEC);
        }
        return durationSeconds;
    }

    static TrackLengthBucket bucketForDurationSeconds(int durationSeconds) {
        long millis = durationSeconds * 1_000L;
        if (millis < 90_000L) {
            return TrackLengthBucket.SHORT;
        }
        if (millis < 150_000L) {
            return TrackLengthBucket.MEDIUM;
        }
        if (millis < 240_000L) {
            return TrackLengthBucket.LONG;
        }
        return TrackLengthBucket.EXTENDED;
    }

    record DurationTarget(int durationSeconds, TrackLengthBucket recordedBucket) {
    }

    static String canonicalModel(String configured) {
        if (configured == null) {
            return StabilityUris.MODEL_STABLE_AUDIO_3;
        }
        String trimmed = configured.trim();
        if (StabilityUris.MODEL_STABLE_AUDIO_2_5.equals(trimmed)) {
            return StabilityUris.MODEL_STABLE_AUDIO_2_5;
        }
        return StabilityUris.MODEL_STABLE_AUDIO_3;
    }

    private void finishGenerate(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
            AtomicReference<CompletableFuture<?>> http,
            RemoteResponse response,
            Throwable error) {
        boolean handedOff = false;
        try {
            handedOff = handlePost(requestId, completion, request, http, response, error);
        } finally {
            if (!handedOff) {
                complete(requestId, completion);
            }
        }
    }

    private boolean handlePost(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
            AtomicReference<CompletableFuture<?>> http,
            RemoteResponse response,
            Throwable error) {
        if (closed || completion.isCancelled()) {
            return false;
        }
        if (error != null || response == null) {
            logTransportFailure(error);
            recordFailure();
            return false;
        }
        int status = response.statusCode();
        if (isAuthOrCredit(status) || isInsufficientCreditFailure(status, response)) {
            markSessionUnavailable(status, response);
            return false;
        }
        if (async) {
            if (status != 202) {
                LOGGER.debug("Stability generate returned HTTP {}", Integer.valueOf(status));
                recordFailure();
                return false;
            }
            String id = generationId(response.body());
            if (id == null) {
                LOGGER.debug("Stability generate response did not include an id");
                recordFailure();
                return false;
            }
            long deadline = pollClock.millis() + pollTimeoutMillis;
            boolean handedOff = enqueuePoll(
                    requestId, completion, request, http, id, deadline, POLL_INITIAL_BACKOFF_MILLIS);
            if (!handedOff && !closed && !completion.isCancelled()) {
                recordFailure();
            }
            return handedOff;
        }
        if (status < 200 || status >= 300) {
            LOGGER.debug("Stability generate returned HTTP {}", Integer.valueOf(status));
            recordFailure();
            return false;
        }
        recordFailure();
        return false;
    }

    private void finishGenerateFile(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
            Path temp,
            RemoteFileBody response,
            Throwable error) {
        try {
            handlePostFile(requestId, completion, request, temp, response, error);
        } finally {
            complete(requestId, completion);
        }
    }

    private void handlePostFile(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
            Path temp,
            RemoteFileBody response,
            Throwable error) {
        if (closed || completion.isCancelled()) {
            deleteQuietly(temp);
            return;
        }
        if (error != null || response == null) {
            deleteQuietly(temp);
            logTransportFailure(error);
            recordFailure();
            return;
        }
        int status = response.statusCode();
        if (isAuthOrCredit(status) || isInsufficientCreditFailure(status, temp)) {
            deleteQuietly(temp);
            markSessionUnavailable(status, temp);
            return;
        }
        if (status < 200 || status >= 300) {
            deleteQuietly(temp);
            LOGGER.debug("Stability generate returned HTTP {}", Integer.valueOf(status));
            recordFailure();
            return;
        }
        finishSave(requestId, request, temp);
    }

    private void onPollFile(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
            AtomicReference<CompletableFuture<?>> http,
            String generationId,
            long deadline,
            long backoffMillis,
            Path temp,
            RemoteFileBody response,
            Throwable error) {
        boolean handedOff = false;
        try {
            if (closed || completion.isCancelled()) {
                deleteQuietly(temp);
                return;
            }
            if (error != null || response == null) {
                deleteQuietly(temp);
                logTransportFailure(error);
                recordFailure();
                return;
            }
            int status = response.statusCode();
            if (isAuthOrCredit(status) || isInsufficientCreditFailure(status, temp)) {
                deleteQuietly(temp);
                markSessionUnavailable(status, temp);
                return;
            }
            if (status == 202) {
                deleteQuietly(temp);
                handedOff = scheduleBackoff(
                        requestId, completion, request, http, generationId, deadline, backoffMillis);
                if (!handedOff && !closed && !completion.isCancelled()) {
                    recordFailure();
                }
                return;
            }
            if (status != 200) {
                deleteQuietly(temp);
                LOGGER.debug("Stability poll returned HTTP {}", Integer.valueOf(status));
                recordFailure();
                return;
            }
            finishSave(requestId, request, temp);
        } finally {
            if (!handedOff) {
                complete(requestId, completion);
            }
        }
    }

    private boolean enqueuePoll(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
            AtomicReference<CompletableFuture<?>> http,
            String generationId,
            long deadline,
            long backoffMillis) {
        if (closed || completion.isCancelled()) {
            return false;
        }
        if (pollClock.millis() >= deadline) {
            LOGGER.debug("Stability poll timed out");
            return false;
        }
        RemoteRequest poll;
        try {
            poll = RemoteRequest.authorizedAudioGet(
                    StabilityUris.audioResult(stabilityBase, generationId), apiKey);
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not build Stability poll URI: {}", ex.getMessage());
            return false;
        }
        Path temp = store.incomingTempFile();
        if (temp == null) {
            LOGGER.debug("Could not open a Stability poll temp file");
            return false;
        }
        CompletableFuture<RemoteFileBody> sent;
        try {
            sent = transport.sendToFile(poll, temp);
        } catch (RuntimeException ex) {
            deleteQuietly(temp);
            LOGGER.debug("Could not dispatch Stability poll: {}", ex.getMessage());
            return false;
        }
        http.set(sent);
        if (completion.isCancelled() || closed) {
            sent.cancel(true);
            deleteQuietly(temp);
            return false;
        }
        sent.whenComplete((response, error) -> onPollFile(
                requestId,
                completion,
                request,
                http,
                generationId,
                deadline,
                backoffMillis,
                temp,
                response,
                error));
        return true;
    }

    private boolean scheduleBackoff(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
            AtomicReference<CompletableFuture<?>> http,
            String generationId,
            long deadline,
            long backoffMillis) {
        long now = pollClock.millis();
        if (now >= deadline) {
            LOGGER.debug("Stability poll timed out");
            return false;
        }
        long delay = Math.min(backoffMillis, deadline - now);
        long nextBackoff = nextBackoff(backoffMillis);
        try {
            transport.execute(() -> waitThenPoll(
                    requestId, completion, request, http, generationId, deadline, delay, nextBackoff));
            return true;
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not schedule Stability poll: {}", ex.getMessage());
            return false;
        }
    }

    private void waitThenPoll(
            String requestId,
            CompletableFuture<Void> completion,
            TrackRequest request,
            AtomicReference<CompletableFuture<?>> http,
            String generationId,
            long deadline,
            long delayMillis,
            long nextBackoff) {
        pollThreads.put(requestId, Thread.currentThread());
        try {
            if (delayMillis > 0L) {
                LOGGER.debug("Stability poll backoff {} ms", Long.valueOf(delayMillis));
                pollClock.sleep(delayMillis);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            LOGGER.debug("Stability poll wait interrupted");
            complete(requestId, completion);
            return;
        } finally {
            pollThreads.remove(requestId, Thread.currentThread());
        }
        if (!enqueuePoll(requestId, completion, request, http, generationId, deadline, nextBackoff)) {
            if (!closed && !completion.isCancelled()) {
                recordFailure();
            }
            complete(requestId, completion);
        }
    }

    private static long nextBackoff(long backoffMillis) {
        if (backoffMillis >= POLL_MAX_BACKOFF_MILLIS) {
            return POLL_MAX_BACKOFF_MILLIS;
        }
        long doubled = backoffMillis * 2L;
        if (doubled <= 0L || doubled > POLL_MAX_BACKOFF_MILLIS) {
            return POLL_MAX_BACKOFF_MILLIS;
        }
        return doubled;
    }

    private void finishSave(String requestId, TrackRequest request, Path wavFile) {
        TrackLengthBucket recorded = recordedBuckets.getOrDefault(
                requestId, request.lengthBucket() == null ? TrackLengthBucket.MEDIUM : request.lengthBucket());
        Path saved = store.persist(wavFile, request.context(), recorded);
        if (saved == null) {
            recordFailure();
            return;
        }
        consecutiveFailures.set(0);
        if (library != null) {
            library.scanNow();
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            LOGGER.debug("Could not delete partial generation file");
        }
    }

    private void recordFailure() {
        if (sessionUnavailable) {
            return;
        }
        int failures = consecutiveFailures.incrementAndGet();
        if (failures >= CONSECUTIVE_FAILURE_PAUSE) {
            markSessionUnavailable();
        }
    }

    private void logOutgoingRequest(int durationSeconds, String prompt) {
        if (!debugLoggingEnabled()) {
            return;
        }
        String resolved = prompt == null ? "" : prompt;
        String text = "BYOK generation request duration=" + durationSeconds
                + " model=" + model
                + " prompt=" + resolved;
        LOGGER.debug("{}", SecretRedactor.redact(text, secretValues()));
    }

    private boolean debugLoggingEnabled() {
        if (configuration == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(configuration.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING));
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private List<String> secretValues() {
        if (apiKey.length() < 4) {
            return List.of();
        }
        return List.of(apiKey);
    }

    private void logTransportFailure(Throwable error) {
        if (exceededSizeCap(error)) {
            LOGGER.warn("Stability WAV response exceeded the size cap; nothing was saved");
            return;
        }
        LOGGER.debug("Stability generate request failed: {}", SecretRedactor.redact(error));
    }

    private void markSessionUnavailable() {
        sessionUnavailable = true;
        LOGGER.debug("Stability BYOK generation is paused for this session");
    }

    private void markSessionUnavailable(int status, RemoteResponse response) {
        markSessionUnavailable();
        SessionErrorHub hub = sessionErrors;
        if (hub == null) {
            return;
        }
        if (status == 401 || status == 403) {
            hub.markStabilityKeyRejected();
            return;
        }
        if (status == 402 || isInsufficientCreditFailure(status, response)) {
            hub.markStabilityCreditsExhausted();
        }
    }

    private void markSessionUnavailable(int status, Path bodyFile) {
        markSessionUnavailable();
        SessionErrorHub hub = sessionErrors;
        if (hub == null) {
            return;
        }
        if (status == 401 || status == 403) {
            hub.markStabilityKeyRejected();
            return;
        }
        if (status == 402 || isInsufficientCreditFailure(status, bodyFile)) {
            hub.markStabilityCreditsExhausted();
        }
    }

    private static boolean isAuthOrCredit(int status) {
        return status == 401 || status == 403 || status == 402;
    }

    private static boolean isInsufficientCreditFailure(int status, RemoteResponse response) {
        if (status >= 200 && status < 300) {
            return false;
        }
        if (response == null || response.body() == null || response.body().length == 0) {
            return false;
        }
        String text = new String(response.body(), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
        return text.contains("insufficient") && text.contains("credit");
    }

    private static boolean isInsufficientCreditFailure(int status, Path bodyFile) {
        if (status >= 200 && status < 300) {
            return false;
        }
        if (bodyFile == null || !Files.isRegularFile(bodyFile)) {
            return false;
        }
        try {
            long size = Files.size(bodyFile);
            if (size <= 0L || size > RemoteLimits.LLM_JSON_MAX_BYTES) {
                return false;
            }
            String text = Files.readString(bodyFile, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            return text.contains("insufficient") && text.contains("credit");
        } catch (IOException ex) {
            return false;
        }
    }

    private static String generationId(byte[] body) {
        if (body == null || body.length == 0) {
            return null;
        }
        try {
            Object parsed = ContractJson.parse(new String(body, StandardCharsets.UTF_8));
            if (!(parsed instanceof Map<?, ?> map)) {
                return null;
            }
            Object id = map.get("id");
            if (!(id instanceof String value) || !safeGenerationId(value)) {
                return null;
            }
            return value;
        } catch (RuntimeException ex) {
            LOGGER.debug("Stability generate id could not be read: {}", ex.getMessage());
            return null;
        }
    }

    private static boolean safeGenerationId(String id) {
        if (id.isEmpty() || id.length() > 128) {
            return false;
        }
        for (int index = 0; index < id.length(); index++) {
            char ch = id.charAt(index);
            boolean ok = (ch >= '0' && ch <= '9')
                    || (ch >= 'a' && ch <= 'z')
                    || (ch >= 'A' && ch <= 'Z')
                    || ch == '-'
                    || ch == '_';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private void interruptPoll(String requestId) {
        Thread sleeping = pollThreads.remove(requestId);
        if (sleeping != null) {
            sleeping.interrupt();
        }
    }

    private void complete(String requestId, CompletableFuture<Void> completion) {
        inFlight.remove(requestId, completion);
        recordedBuckets.remove(requestId);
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
