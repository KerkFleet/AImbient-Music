package com.kerkfleet.aimbientmusic.remote.stability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.notice.NoticeSink;
import com.kerkfleet.aimbientmusic.client.notice.SessionNoticePoster;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Stability 401/403/402 and save failures raise once-per-session notices.
 * Fake HTTP and fake storage only.
 */
class StabilitySessionErrorNoticeTest {

    private static final String KEY = "stability-test-key-value";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Stability 401 and 403 raise the key-rejected notice and pause generation")
    void authFailuresRaiseKeyRejected() throws Exception {
        assertAuth(401);
        assertAuth(403);
    }

    @Test
    @DisplayName("Stability 402 raises the credits notice and pauses generation")
    void creditFailureRaisesCreditsNotice() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.status(402);
            Harness harness = open(server, tempDir.resolve("tracks-402"));
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.requestAsync(request(), "credit");
                await(harness.port, "credit");
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                assertEquals(List.of(SessionErrorHub.STABILITY_CREDITS), sink.keys);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("An insufficient-credit Stability body raises the credits notice")
    void insufficientCreditBodyRaisesCreditsNotice() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.on(StabilityHttpFixture.PATH, exchange -> {
                byte[] body = "{\"error\":\"insufficient credits\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(400, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            Harness harness = open(server, tempDir.resolve("tracks-insufficient"));
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.requestAsync(request(), "credit-body");
                await(harness.port, "credit-body");
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                assertEquals(List.of(SessionErrorHub.STABILITY_CREDITS), sink.keys);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("An unwritable tracks folder raises the save-failed notice once")
    void unwritableTracksRaiseSaveFailed() throws Exception {
        Path blocked = tempDir.resolve("not-a-dir");
        Files.writeString(blocked, "blocked");
        StabilityTrackStore store = new StabilityTrackStore(blocked);
        SessionErrorHub hub = new SessionErrorHub();
        store.setSessionErrors(hub);
        RecordingSink sink = new RecordingSink();
        assertFalse(store.writable());
        assertFalse(store.writable());
        SessionNoticePoster.flush(hub, true, sink);
        assertEquals(List.of(SessionErrorHub.SAVE_FAILED), sink.keys);
    }

    private void assertAuth(int status) throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.status(status);
            Harness harness = open(server, tempDir.resolve("tracks-" + status));
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.requestAsync(request(), "auth-" + status);
                await(harness.port, "auth-" + status);
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                assertEquals(List.of(SessionErrorHub.STABILITY_KEY_REJECTED), sink.keys);
                harness.port.requestAsync(request(), "auth-again-" + status);
                await(harness.port, "auth-again-" + status);
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(1, sink.keys.size());
                assertEquals(1, server.requests.get());
            } finally {
                harness.close();
            }
        }
    }

    private Harness open(StabilityHttpFixture server, Path tracks) throws Exception {
        Files.createDirectories(tracks);
        LocalTrackLibrary library = new LocalTrackLibrary(tracks);
        library.scanNow();
        RemoteHttpTransport transport = new RemoteHttpTransport();
        SessionErrorHub hub = new SessionErrorHub();
        StabilityGenerationPort port = new StabilityGenerationPort(
                transport, URI.create(server.baseUrl()), KEY, tracks, library);
        port.setSessionErrors(hub);
        return new Harness(library, transport, port, hub);
    }

    private static TrackRequest request() {
        ContextFingerprint context = new ContextFingerprint(
                "overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
        return new TrackRequest(context, TrackLengthBucket.SHORT, PlaybackPriority.AMBIENT, false);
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
