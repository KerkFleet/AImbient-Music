package com.kerkfleet.aimbientmusic.remote.stability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.notice.NoticeSink;
import com.kerkfleet.aimbientmusic.client.notice.SessionNoticePoster;
import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.library.SyntheticWav;
import com.kerkfleet.aimbientmusic.prompt.ContextPromptBuilder;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.llm.LlmDirector;

/**
 * LLM 401/403 stops later LLM calls, WARNs once, and raises one session notice.
 * Fake HTTP only. Zero generation credits.
 */
class LlmKeyRejectedSessionTest {

    private static final String STABILITY_KEY = "stability-test-key-value";
    private static final String LLM_KEY = "dummy-llm-api-key-never-log";
    private static final String BODY_SECRET = "response-body-secret-never-chat";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("LLM 401 makes exactly one LLM call, WARNs once, and uses the deterministic prompt")
    void llm401StopsLaterCalls() throws Exception {
        assertRejected(401);
    }

    @Test
    @DisplayName("LLM 403 makes exactly one LLM call, WARNs once, and uses the deterministic prompt")
    void llm403StopsLaterCalls() throws Exception {
        assertRejected(403);
    }

    @Test
    @DisplayName("A one-off LLM timeout posts nothing and later calls still run")
    void timeoutDoesNotStopLaterCalls() throws Exception {
        try (LlmHttpFixture llm = LlmHttpFixture.start();
                StabilityHttpFixture stability = StabilityHttpFixture.start()) {
            llm.hang();
            stability.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(stability, llm, Duration.ofMillis(300));
            try {
                harness.port.requestAsync(request(), "timeout-1");
                await(harness.port, "timeout-1");
                llm.chat("Calm forest ambience");
                harness.port.requestAsync(request(), "timeout-2");
                await(harness.port, "timeout-2");
                assertEquals(2, llm.requests.get());
                assertTrue(harness.hub.raisedKeys().isEmpty());
            } finally {
                harness.close();
            }
        }
    }

    private void assertRejected(int status) throws Exception {
        try (LlmHttpFixture llm = LlmHttpFixture.start();
                StabilityHttpFixture stability = StabilityHttpFixture.start();
                LogCapture logs = LogCapture.attach(LlmDirector.class)) {
            llm.raw(status, "{\"error\":\"" + BODY_SECRET + "\",\"key\":\"" + LLM_KEY + "\"}");
            stability.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(stability, llm, Duration.ofSeconds(2));
            RecordingSink sink = new RecordingSink();
            try {
                TrackRequest first = request();
                harness.port.requestAsync(first, "reject-1");
                await(harness.port, "reject-1");
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(1, llm.requests.get());
                assertEquals(1, stability.requests.get());
                assertTrue(stability.lastBody.get().contains(ContextPromptBuilder.build(first)));
                assertEquals(List.of(SessionErrorHub.LLM_KEY_REJECTED), sink.keys);
                assertEquals(1, logs.warnCount());
                assertTrue(logs.joined().contains("key was rejected"));
                assertFalse(logs.joined().contains(LLM_KEY));
                assertFalse(logs.joined().contains(BODY_SECRET));
                assertFalse(sink.keys.toString().contains(LLM_KEY));
                assertFalse(sink.keys.toString().contains(BODY_SECRET));

                harness.port.requestAsync(request(), "reject-2");
                await(harness.port, "reject-2");
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(1, llm.requests.get(), "later requests must not call the LLM again");
                assertEquals(2, stability.requests.get());
                assertEquals(1, sink.keys.size());
                assertEquals(1, logs.warnCount());
            } finally {
                harness.close();
            }
        }
    }

    private Harness open(StabilityHttpFixture stability, LlmHttpFixture llm, Duration timeout)
            throws Exception {
        Path tracks = tempDir.resolve("tracks-" + llm.baseUrl().hashCode() + "-" + timeout.toMillis());
        Files.createDirectories(tracks);
        LocalTrackLibrary library = new LocalTrackLibrary(tracks);
        library.scanNow();
        RemoteHttpTransport transport = new RemoteHttpTransport();
        SessionErrorHub hub = new SessionErrorHub();
        LlmDirector director = new LlmDirector(
                transport, URI.create(llm.baseUrl()), "gpt-6-luna", LLM_KEY, timeout);
        director.setSessionErrors(hub);
        StabilityGenerationPort port = new StabilityGenerationPort(
                transport, URI.create(stability.baseUrl()), STABILITY_KEY, tracks, library, director);
        port.setSessionErrors(hub);
        return new Harness(library, transport, port, hub);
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

    private record Harness(
            LocalTrackLibrary library,
            RemoteHttpTransport transport,
            StabilityGenerationPort port,
            SessionErrorHub hub) {
        void close() {
            port.close();
            library.close();
            transport.close();
        }
    }

    private static final class RecordingSink implements NoticeSink {
        private final List<String> keys = new ArrayList<>();

        @Override
        public void post(String langKey) {
            keys.add(langKey);
        }
    }
}
