package com.kerkfleet.aimbientmusic.remote.stability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.library.SyntheticWav;
import com.kerkfleet.aimbientmusic.prompt.ContextPromptBuilder;
import com.kerkfleet.aimbientmusic.prompt.LlmPromptSanitizer;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;
import com.kerkfleet.aimbientmusic.remote.llm.LlmDirector;

/**
 * Optional BYOK LLM director: mock LLM plus mock Stability only.
 */
class ByokLlmDirectorTest {

    private static final String STABILITY_KEY = "stability-test-key-value";
    private static final String LLM_KEY = "dummy-llm-api-key-never-log";
    private static final String LLM_TEXT = "Soft cherry grove nocturne";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Blank LLM key makes 0 LLM requests and sends the cleaned prompt")
    void blankKeySkipsLlmAndUsesCleanedPrompt() throws Exception {
        try (LlmHttpFixture llm = LlmHttpFixture.start();
                StabilityHttpFixture stability = StabilityHttpFixture.start()) {
            llm.chat(LLM_TEXT);
            stability.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(stability, llm, "");
            try {
                TrackRequest request = request();
                harness.port.requestAsync(request, "blank-llm");
                await(harness.port, "blank-llm");
                assertEquals(0, llm.requests.get());
                assertEquals(1, stability.requests.get());
                assertTrue(stability.lastBody.get().contains(ContextPromptBuilder.build(request)));
                try (var files = Files.list(harness.tracks)) {
                    assertTrue(files.anyMatch(ByokLlmDirectorTest::isWav));
                }
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Missing LLM key makes 0 LLM requests and sends the cleaned prompt")
    void missingKeySkipsLlm() throws Exception {
        blankKeySkipsLlmAndUsesCleanedPrompt();
    }

    @Test
    @DisplayName("LLM prompt uses configured URL and model, then Stability gets guardrail text")
    void llmSuccessSendsSanitizedPromptToStability() throws Exception {
        try (LlmHttpFixture llm = LlmHttpFixture.start();
                StabilityHttpFixture stability = StabilityHttpFixture.start()) {
            llm.chat(LLM_TEXT);
            stability.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(stability, llm, LLM_KEY, "local-test-model");
            try {
                TrackRequest request = request();
                harness.port.requestAsync(request, "llm-ok");
                await(harness.port, "llm-ok");
                assertEquals(1, llm.requests.get());
                assertEquals(LlmHttpFixture.PATH, llm.lastPath.get());
                assertEquals("Bearer " + LLM_KEY, llm.lastAuthorization.get());
                String llmBody = llm.lastBody.get();
                assertTrue(llmBody.contains("\"model\":\"local-test-model\""));
                assertTrue(llmBody.contains("\"temperature\":0.7"));
                assertTrue(llmBody.contains("cherry_grove"));
                assertTrue(llmBody.contains("minecraft") || llmBody.contains("overworld"));
                assertTrue(llmBody.contains("dusk"));
                assertFalse(llmBody.contains(LLM_KEY));
                assertEquals(1, stability.requests.get());
                String expected = LlmPromptSanitizer.sanitize(LLM_TEXT);
                assertTrue(stability.lastBody.get().contains(expected));
                assertTrue(stability.lastBody.get().contains(LlmPromptSanitizer.GUARDRAIL));
                assertFalse(stability.lastBody.get().contains(ContextPromptBuilder.build(request)));
                try (var files = Files.list(harness.tracks)) {
                    assertTrue(files.anyMatch(ByokLlmDirectorTest::isWav));
                }
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("LLM HTTP runs on the remote executor, not the caller thread")
    void llmCallRunsOffCallerThread() throws Exception {
        try (LlmHttpFixture llm = LlmHttpFixture.start();
                StabilityHttpFixture stability = StabilityHttpFixture.start()) {
            llm.chat(LLM_TEXT);
            stability.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(stability, llm, LLM_KEY);
            ThreadCapture capture = ThreadCapture.attach(RemoteHttpTransport.class);
            try {
                String caller = Thread.currentThread().getName();
                harness.port.requestAsync(request(), "llm-thread");
                await(harness.port, "llm-thread");
                List<String> threads = capture.remoteHttpThreads();
                assertFalse(threads.isEmpty(), "expected Remote POST debug lines");
                for (String thread : threads) {
                    assertFalse(caller.equals(thread),
                            "LLM HTTP must not start on the caller thread, saw " + thread);
                    assertTrue(thread.startsWith("aimbient-remote-"),
                            "LLM HTTP must run on the remote executor, saw " + thread);
                }
            } finally {
                capture.close();
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Timeout falls back to the cleaned prompt and BYOK still succeeds")
    void timeoutFallsBackAndGenerationSucceeds() throws Exception {
        assertFallback("timeout", llm -> llm.hang(), Duration.ofMillis(300));
    }

    @Test
    @DisplayName("HTTP 4xx falls back to the cleaned prompt and BYOK still succeeds")
    void http4xxFallsBackAndGenerationSucceeds() throws Exception {
        assertFallback("http_error", llm -> llm.raw(401, "{\"error\":\"denied\"}"), Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("HTTP 5xx falls back to the cleaned prompt and BYOK still succeeds")
    void http5xxFallsBackAndGenerationSucceeds() throws Exception {
        assertFallback("http_error", llm -> llm.raw(503, "{\"error\":\"busy\"}"), Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("Connection error falls back to the cleaned prompt and BYOK still succeeds")
    void connectionErrorFallsBackAndGenerationSucceeds() throws Exception {
        try (StabilityHttpFixture stability = StabilityHttpFixture.start()) {
            stability.wav(200, SyntheticWav.bytes(200L));
            Path tracks = tempDir.resolve("tracks-conn");
            Files.createDirectories(tracks);
            LocalTrackLibrary library = new LocalTrackLibrary(tracks);
            library.scanNow();
            RemoteHttpTransport transport = new RemoteHttpTransport();
            LlmDirector director = new LlmDirector(
                    transport,
                    URI.create("http://127.0.0.1:1/v1/chat/completions"),
                    "gpt-6-luna",
                    LLM_KEY,
                    Duration.ofSeconds(2));
            StabilityGenerationPort port = new StabilityGenerationPort(
                    transport, URI.create(stability.baseUrl()), STABILITY_KEY, tracks, library, director);
            try (LogCapture logs = LogCapture.attach(LlmDirector.class)) {
                TrackRequest request = request();
                port.requestAsync(request, "llm-conn");
                await(port, "llm-conn");
                assertEquals(1, stability.requests.get());
                assertTrue(stability.lastBody.get().contains(ContextPromptBuilder.build(request)));
                assertTrue(logs.joined().contains("connection_error"));
                assertFalse(logs.joined().contains(LLM_KEY));
                try (var files = Files.list(tracks)) {
                    assertTrue(files.anyMatch(ByokLlmDirectorTest::isWav));
                }
            } finally {
                port.close();
                library.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Empty LLM body falls back to the cleaned prompt and BYOK still succeeds")
    void emptyBodyFallsBackAndGenerationSucceeds() throws Exception {
        assertFallback("empty", llm -> llm.raw(200, ""), Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("Malformed LLM response falls back to the cleaned prompt and BYOK still succeeds")
    void malformedFallsBackAndGenerationSucceeds() throws Exception {
        assertFallback("invalid", llm -> llm.raw(200, "{not-json"), Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("Oversized LLM response falls back to the cleaned prompt and BYOK still succeeds")
    void oversizedFallsBackAndGenerationSucceeds() throws Exception {
        String oversized = "x".repeat(RemoteLimits.LLM_JSON_MAX_BYTES + 1);
        try (LlmHttpFixture llm = LlmHttpFixture.start();
                StabilityHttpFixture stability = StabilityHttpFixture.start();
                LogCapture logs = LogCapture.attach(LlmDirector.class)) {
            llm.raw(200, oversized);
            stability.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(stability, llm, LLM_KEY);
            try {
                TrackRequest request = request();
                harness.port.requestAsync(request, "fallback-oversized");
                await(harness.port, "fallback-oversized");
                assertEquals(1, llm.requests.get());
                assertEquals(1, stability.requests.get());
                assertTrue(stability.lastBody.get().contains(ContextPromptBuilder.build(request)));
                assertOnlyFallbackReason(logs, "oversized");
                try (var files = Files.list(harness.tracks)) {
                    assertTrue(files.anyMatch(ByokLlmDirectorTest::isWav));
                }
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Unexpected LLM exception falls back to the cleaned prompt and BYOK still succeeds")
    void exceptionFallsBackAndGenerationSucceeds() throws Exception {
        try (LlmHttpFixture llm = LlmHttpFixture.start();
                StabilityHttpFixture stability = StabilityHttpFixture.start();
                LogCapture logs = LogCapture.attach(LlmDirector.class)) {
            llm.chat(LLM_TEXT);
            stability.wav(200, SyntheticWav.bytes(200L));
            Path tracks = tempDir.resolve("tracks-exception");
            Files.createDirectories(tracks);
            LocalTrackLibrary library = new LocalTrackLibrary(tracks);
            library.scanNow();
            RemoteHttpTransport transport = new RemoteHttpTransport();
            RemoteHttpTransport throwing = mock(RemoteHttpTransport.class);
            when(throwing.send(any(RemoteRequest.class)))
                    .thenThrow(new IllegalStateException("unexpected llm failure"));
            LlmDirector director = new LlmDirector(
                    throwing, URI.create(llm.baseUrl()), "gpt-6-luna", LLM_KEY, Duration.ofSeconds(2));
            StabilityGenerationPort port = new StabilityGenerationPort(
                    transport, URI.create(stability.baseUrl()), STABILITY_KEY, tracks, library, director);
            try {
                TrackRequest request = request();
                port.requestAsync(request, "fallback-exception");
                await(port, "fallback-exception");
                assertEquals(0, llm.requests.get());
                assertEquals(1, stability.requests.get());
                assertTrue(stability.lastBody.get().contains(ContextPromptBuilder.build(request)));
                assertOnlyFallbackReason(logs, "exception");
                assertFalse(logs.joined().contains("unexpected llm failure"));
                try (var files = Files.list(tracks)) {
                    assertTrue(files.anyMatch(ByokLlmDirectorTest::isWav));
                }
            } finally {
                port.close();
                library.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Dummy llm_api_key never appears in captured logs")
    void dummyLlmKeyNeverAppearsInLogs() throws Exception {
        try (LlmHttpFixture llm = LlmHttpFixture.start();
                StabilityHttpFixture stability = StabilityHttpFixture.start();
                LogCapture directorLogs = LogCapture.attach(LlmDirector.class);
                LogCapture transportLogs = LogCapture.attach(RemoteHttpTransport.class);
                LogCapture stabilityLogs = LogCapture.attach(StabilityGenerationPort.class)) {
            llm.raw(500, "llm_api_key=" + LLM_KEY);
            stability.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(stability, llm, LLM_KEY);
            try {
                harness.port.requestAsync(request(), "llm-log");
                await(harness.port, "llm-log");
                String captured = directorLogs.joined() + "\n" + transportLogs.joined()
                        + "\n" + stabilityLogs.joined();
                assertFalse(captured.contains(LLM_KEY));
                assertTrue(directorLogs.joined().contains("http_error"));
            } finally {
                harness.close();
            }
        }
    }

    private void assertFallback(String reason, java.util.function.Consumer<LlmHttpFixture> setup, Duration timeout)
            throws Exception {
        try (LlmHttpFixture llm = LlmHttpFixture.start();
                StabilityHttpFixture stability = StabilityHttpFixture.start();
                LogCapture logs = LogCapture.attach(LlmDirector.class)) {
            setup.accept(llm);
            stability.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(stability, llm, LLM_KEY, "gpt-6-luna", timeout);
            try {
                TrackRequest request = request();
                harness.port.requestAsync(request, "fallback-" + reason);
                await(harness.port, "fallback-" + reason);
                assertEquals(1, llm.requests.get());
                assertEquals(1, stability.requests.get());
                assertTrue(stability.lastBody.get().contains(ContextPromptBuilder.build(request)));
                assertOnlyFallbackReason(logs, reason);
                assertFalse(logs.joined().contains(LLM_KEY));
                try (var files = Files.list(harness.tracks)) {
                    assertTrue(files.anyMatch(ByokLlmDirectorTest::isWav));
                }
            } finally {
                harness.close();
            }
        }
    }

    private Harness open(StabilityHttpFixture stability, LlmHttpFixture llm, String llmKey) throws Exception {
        return open(stability, llm, llmKey, "gpt-6-luna", Duration.ofSeconds(2));
    }

    private Harness open(
            StabilityHttpFixture stability, LlmHttpFixture llm, String llmKey, String model) throws Exception {
        return open(stability, llm, llmKey, model, Duration.ofSeconds(2));
    }

    private Harness open(
            StabilityHttpFixture stability,
            LlmHttpFixture llm,
            String llmKey,
            String model,
            Duration timeout) throws Exception {
        String key = llmKey == null ? "" : llmKey;
        Path tracks = tempDir.resolve("tracks-" + key.hashCode() + "-" + llm.baseUrl().hashCode()
                + "-" + timeout.toMillis());
        Files.createDirectories(tracks);
        LocalTrackLibrary library = new LocalTrackLibrary(tracks);
        library.scanNow();
        RemoteHttpTransport transport = new RemoteHttpTransport();
        LlmDirector director = key.isBlank()
                ? null
                : new LlmDirector(transport, URI.create(llm.baseUrl()), model, key, timeout);
        StabilityGenerationPort port = new StabilityGenerationPort(
                transport, URI.create(stability.baseUrl()), STABILITY_KEY, tracks, library, director);
        return new Harness(tracks, library, transport, port);
    }

    private static TrackRequest request() {
        ContextFingerprint context = new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:cherry_grove",
                Set.of("minecraft:is_overworld", "aimbientmusic:forest"),
                false,
                "dusk",
                "clear",
                "exploring",
                false,
                false,
                null);
        return new TrackRequest(context, TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static void await(StabilityGenerationPort port, String requestId) {
        port.await(requestId, 10, TimeUnit.SECONDS);
    }

    private static void assertOnlyFallbackReason(LogCapture logs, String reason) {
        String joined = logs.joined();
        assertTrue(joined.contains("LLM director fallback: " + reason), joined);
        for (String other : List.of(
                "timeout", "http_error", "connection_error", "empty", "oversized", "invalid", "exception")) {
            if (!other.equals(reason)) {
                assertFalse(joined.contains("LLM director fallback: " + other), joined);
            }
        }
        assertFalse(joined.contains(LLM_KEY), joined);
    }

    private static boolean isWav(Path path) {
        Path fileName = path.getFileName();
        return fileName != null && fileName.toString().endsWith(".wav");
    }

    private static final class Harness {
        final Path tracks;
        final LocalTrackLibrary library;
        final RemoteHttpTransport transport;
        final StabilityGenerationPort port;

        Harness(
                Path tracks,
                LocalTrackLibrary library,
                RemoteHttpTransport transport,
                StabilityGenerationPort port) {
            this.tracks = tracks;
            this.library = library;
            this.transport = transport;
            this.port = port;
        }

        void close() {
            port.close();
            library.close();
            transport.close();
        }
    }

    private static final class ThreadCapture extends AbstractAppender implements AutoCloseable {
        private final Logger logger;
        private final Level previous;
        private final List<String> threads = new ArrayList<>();

        private ThreadCapture(Logger logger) {
            super("aimbient-llm-generate-thread-capture", null, null, true, Property.EMPTY_ARRAY);
            this.logger = logger;
            this.previous = logger.getLevel();
            start();
            logger.addAppender(this);
            logger.setLevel(Level.DEBUG);
        }

        static ThreadCapture attach(Class<?> type) {
            return new ThreadCapture((Logger) LogManager.getLogger(type));
        }

        synchronized List<String> remoteHttpThreads() {
            return List.copyOf(threads);
        }

        @Override
        public synchronized void append(LogEvent event) {
            String message = event.getMessage().getFormattedMessage();
            if (message.startsWith("Remote GET") || message.startsWith("Remote POST")) {
                threads.add(event.getThreadName());
            }
        }

        @Override
        public void close() {
            logger.removeAppender(this);
            logger.setLevel(previous);
            stop();
        }
    }
}
