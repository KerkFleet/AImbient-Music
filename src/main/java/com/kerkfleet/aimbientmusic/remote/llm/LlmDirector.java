package com.kerkfleet.aimbientmusic.remote.llm;

import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeoutException;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.contract.v1.ContractJson;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.prompt.ContextPromptBuilder;
import com.kerkfleet.aimbientmusic.prompt.LlmPromptSanitizer;
import com.kerkfleet.aimbientmusic.prompt.LlmSceneFields;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteResponse;

/**
 * Optional BYOK LLM music director.
 *
 * A blank key makes zero LLM requests. Failures fall back to
 * {@link ContextPromptBuilder} and never fail generation. Logs carry only a
 * fallback reason code.
 */
public final class LlmDirector {

    static final String FALLBACK_TIMEOUT = "timeout";
    static final String FALLBACK_HTTP = "http_error";
    static final String FALLBACK_CONNECTION = "connection_error";
    static final String FALLBACK_EMPTY = "empty";
    static final String FALLBACK_OVERSIZED = "oversized";
    static final String FALLBACK_INVALID = "invalid";
    static final String FALLBACK_EXCEPTION = "exception";

    private static final Logger LOGGER = LogManager.getLogger(LlmDirector.class);
    private static final double TEMPERATURE = 0.7d;
    private static final String SYSTEM_PROMPT =
            "Write one instrumental music prompt from the structured scene fields. "
                    + "Reply with the prompt text only.";

    private final RemoteHttpTransport transport;
    private final URI endpoint;
    private final String model;
    private final String apiKey;
    private final Duration timeout;
    private volatile SessionErrorHub sessionErrors = new SessionErrorHub();

    /**
     * Production director with the spec timeout.
     *
     * @param transport HTTP transport
     * @param endpoint  chat-completions URL
     * @param model     model name
     * @param apiKey    player LLM key, or blank
     */
    public LlmDirector(RemoteHttpTransport transport, URI endpoint, String model, String apiKey) {
        this(transport, endpoint, model, apiKey, RemoteLimits.LLM_TIMEOUT);
    }

    /**
     * Director with an explicit timeout. Tests use a short value.
     *
     * @param transport HTTP transport
     * @param endpoint  chat-completions URL
     * @param model     model name
     * @param apiKey    player LLM key, or blank
     * @param timeout   LLM request timeout
     */
    public LlmDirector(
            RemoteHttpTransport transport,
            URI endpoint,
            String model,
            String apiKey,
            Duration timeout) {
        this.transport = Objects.requireNonNull(transport, "transport cannot be null");
        this.endpoint = Objects.requireNonNull(endpoint, "endpoint cannot be null");
        this.model = model == null || model.isBlank() ? "gpt-6-luna" : model.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.timeout = timeout == null ? RemoteLimits.LLM_TIMEOUT : timeout;
    }

    /**
     * True when a non-blank key is configured.
     *
     * @return whether LLM requests should be sent
     */
    public boolean enabled() {
        return !apiKey.isBlank() && !sessionErrors.llmKeyRejected();
    }

    /**
     * Game-session error memory. A 401/403 stops later LLM calls.
     *
     * @param sessionErrors shared hub, or null to keep a private hub
     */
    public void setSessionErrors(SessionErrorHub sessionErrors) {
        if (sessionErrors != null) {
            this.sessionErrors = sessionErrors;
        }
    }

    /**
     * Resolves the Stability prompt. Never completes exceptionally.
     *
     * @param request track request
     * @return prompt future
     */
    public CompletableFuture<String> resolve(TrackRequest request) {
        Objects.requireNonNull(request, "request cannot be null");
        String fallback = ContextPromptBuilder.build(request);
        if (!enabled()) {
            return CompletableFuture.completedFuture(fallback);
        }
        try {
            RemoteRequest http = RemoteRequest.postJson(
                    endpoint,
                    requestBody(request),
                    apiKey,
                    false,
                    RemoteLimits.LLM_JSON_MAX_BYTES)
                    .withTimeout(timeout);
            CompletableFuture<RemoteResponse> sent = transport.send(http);
            CompletableFuture<String> resolved = sent.handle(
                    (response, error) -> finish(fallback, response, error));
            resolved.whenComplete((ignored, error) -> {
                if (resolved.isCancelled()) {
                    sent.cancel(true);
                }
            });
            return resolved;
        } catch (RuntimeException ex) {
            logFallback(FALLBACK_EXCEPTION);
            return CompletableFuture.completedFuture(fallback);
        }
    }

    String requestBody(TrackRequest request) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("temperature", Double.valueOf(TEMPERATURE));
        Map<String, Object> system = new LinkedHashMap<>();
        system.put("role", "system");
        system.put("content", SYSTEM_PROMPT);
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("role", "user");
        user.put("content", LlmJson.stringify(LlmSceneFields.from(request)));
        payload.put("messages", List.of(system, user));
        return LlmJson.stringify(payload);
    }

    private String finish(String fallback, RemoteResponse response, Throwable error) {
        try {
            if (error != null) {
                logFallback(reasonFor(error));
                return fallback;
            }
            if (response == null) {
                logFallback(FALLBACK_EXCEPTION);
                return fallback;
            }
            int status = response.statusCode();
            if (status == 401 || status == 403) {
                rejectKey();
                return fallback;
            }
            if (status < 200 || status >= 300) {
                logFallback(FALLBACK_HTTP);
                return fallback;
            }
            byte[] body = response.body();
            if (body.length == 0) {
                logFallback(FALLBACK_EMPTY);
                return fallback;
            }
            if (body.length > RemoteLimits.LLM_JSON_MAX_BYTES) {
                logFallback(FALLBACK_OVERSIZED);
                return fallback;
            }
            String text = new String(body, StandardCharsets.UTF_8);
            if (text.isBlank()) {
                logFallback(FALLBACK_EMPTY);
                return fallback;
            }
            String content = extractContent(text);
            if (content == null) {
                logFallback(FALLBACK_INVALID);
                return fallback;
            }
            if (content.isBlank()) {
                logFallback(FALLBACK_EMPTY);
                return fallback;
            }
            if (content.length() > RemoteLimits.LLM_JSON_MAX_BYTES) {
                logFallback(FALLBACK_OVERSIZED);
                return fallback;
            }
            String sanitized = LlmPromptSanitizer.sanitize(content);
            if (sanitized.isEmpty()) {
                logFallback(FALLBACK_EMPTY);
                return fallback;
            }
            return sanitized;
        } catch (RuntimeException ex) {
            logFallback(FALLBACK_EXCEPTION);
            return fallback;
        }
    }

    static String extractContent(String json) {
        Object parsed;
        try {
            parsed = ContractJson.parse(json);
        } catch (RuntimeException ex) {
            return null;
        }
        if (!(parsed instanceof Map<?, ?> root)) {
            return null;
        }
        Object choices = root.get("choices");
        if (!(choices instanceof List<?> list) || list.isEmpty()) {
            return null;
        }
        Object first = list.get(0);
        if (!(first instanceof Map<?, ?> choice)) {
            return null;
        }
        Object message = choice.get("message");
        if (!(message instanceof Map<?, ?> messageMap)) {
            Object text = choice.get("text");
            return text instanceof String value ? value : null;
        }
        return contentText(messageMap.get("content"));
    }

    private static String contentText(Object content) {
        if (content instanceof String text) {
            return text;
        }
        if (!(content instanceof List<?> parts)) {
            return null;
        }
        StringBuilder joined = new StringBuilder();
        for (Object part : parts) {
            if (part instanceof String text) {
                joined.append(text);
            } else if (part instanceof Map<?, ?> map) {
                Object text = map.get("text");
                if (text instanceof String value) {
                    joined.append(value);
                }
            }
        }
        return joined.toString();
    }

    private static String reasonFor(Throwable error) {
        Throwable current = unwrap(error);
        while (current != null) {
            if (current instanceof HttpTimeoutException || current instanceof TimeoutException) {
                return FALLBACK_TIMEOUT;
            }
            if (current instanceof ConnectException || current instanceof UnknownHostException) {
                return FALLBACK_CONNECTION;
            }
            String message = current.getMessage();
            if (message != null) {
                String folded = message.toLowerCase(Locale.ROOT);
                if (folded.contains("exceeded size cap")) {
                    return FALLBACK_OVERSIZED;
                }
                if (folded.contains("timed out") || folded.contains("timeout")) {
                    return FALLBACK_TIMEOUT;
                }
            }
            current = current.getCause();
        }
        return FALLBACK_CONNECTION;
    }

    private static Throwable unwrap(Throwable error) {
        if (error instanceof CompletionException && error.getCause() != null) {
            return error.getCause();
        }
        return error;
    }

    private void rejectKey() {
        sessionErrors.markLlmKeyRejected();
        if (sessionErrors.markLlmKeyRejectedWarned()) {
            LOGGER.warn("LLM prompt enhancement is off for this session because the key was rejected");
        }
    }

    private static void logFallback(String reason) {
        LOGGER.debug("LLM director fallback: {}", reason);
    }
}
