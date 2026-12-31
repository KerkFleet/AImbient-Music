package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.notice.NoticeSink;
import com.kerkfleet.aimbientmusic.client.notice.SessionNoticePoster;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.remote.RemoteBackoff;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Hosted 401, credits, Library Pass ended, unreachable-after-retries, and save
 * failures. Fake HTTP, fake storage, fake clocks, and fixed seeds only.
 */
class HostedSessionErrorNoticeTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Hosted generate 401 and status 401 raise the sign-in notice once")
    void hosted401RaisesSignInNotice() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 401, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.invalid-token.valid.json"));
            Harness harness = open(server, tempDir.resolve("tracks-401"));
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-401");
                HostedTestSupport.await(harness.port, "req-401");
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(List.of(SessionErrorHub.HOSTED_SIGN_IN_EXPIRED), sink.keys);
            } finally {
                harness.close();
            }
        }
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 401, "{\"error\":\"invalid\"}");
            Harness harness = open(server, tempDir.resolve("tracks-status-401"));
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(List.of(SessionErrorHub.HOSTED_SIGN_IN_EXPIRED), sink.keys);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Hosted 402 insufficient credits raises type 5 and spend cap stays type 8")
    void creditsAndSpendCapStaySeparate() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 402, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.insufficient-credits.valid.json"));
            Harness harness = open(server, tempDir.resolve("tracks-credits"));
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-402");
                HostedTestSupport.await(harness.port, "req-402");
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(List.of(SessionErrorHub.HOSTED_CREDITS), sink.keys);
                assertFalse(harness.port.spendCapReached());
                harness.hub.markExistingAlert(SessionErrorHub.HOSTED_SPEND_CAP);
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(
                        List.of(SessionErrorHub.HOSTED_CREDITS, SessionErrorHub.HOSTED_SPEND_CAP),
                        sink.keys);
            } finally {
                harness.close();
            }
        }
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 402, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.spend-cap.valid.json"));
            Harness harness = open(server, tempDir.resolve("tracks-spend-cap"));
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-cap");
                HostedTestSupport.await(harness.port, "req-cap");
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertTrue(sink.keys.isEmpty(), "spend cap stays on the existing type 8 alert");
                assertTrue(harness.port.spendCapReached());
                harness.hub.markExistingAlert(SessionErrorHub.HOSTED_SPEND_CAP);
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(List.of(SessionErrorHub.HOSTED_SPEND_CAP), sink.keys);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Library Pass ending raises the shared type 5 notice once")
    void libraryPassEndedRaisesType5() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            AtomicBoolean pass = new AtomicBoolean(true);
            server.on("/v1/account/status", exchange -> {
                String body = pass.get()
                        ? HostedTestSupport.libraryPassStatus(server.url("/pass.json"))
                        : HostedTestSupport.freeStatus();
                HostedHttpFixture.write(exchange, 200, "application/json", HostedHttpFixture.utf8(body), null);
            });
            Harness harness = open(server, tempDir.resolve("tracks-pass"));
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                assertTrue(harness.port.accounts().snapshot().usesLibraryPassCatalog());
                pass.set(false);
                harness.port.accounts().refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(List.of(SessionErrorHub.LIBRARY_PASS_ENDED), sink.keys);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Hosted connection failures post nothing until retries are exhausted")
    void unreachableAfterRetriesPostsOnce() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 503, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.provider-unavailable.valid.json"));
            Harness harness = open(server, tempDir.resolve("tracks-503"));
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-503");
                HostedTestSupport.await(harness.port, "req-503");
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertTrue(sink.keys.isEmpty(), "the first failure is still inside retry/backoff");

                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-503-early");
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertTrue(sink.keys.isEmpty());
                assertEquals(1, server.generateRequests.get());

                harness.clock.advanceMillis(RemoteBackoff.INITIAL_DELAY_MS);
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-503-later");
                HostedTestSupport.await(harness.port, "req-503-later");
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(List.of(SessionErrorHub.HOSTED_UNREACHABLE), sink.keys);
                assertEquals(2, server.generateRequests.get());

                harness.clock.advanceMillis(RemoteBackoff.INITIAL_DELAY_MS * 2);
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-503-again");
                HostedTestSupport.await(harness.port, "req-503-again");
                SessionNoticePoster.flush(harness.hub, true, sink);
                assertEquals(1, sink.keys.size());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("An unwritable hosted tracks folder raises the save-failed notice once")
    void unwritableTracksRaiseSaveFailed() throws Exception {
        Path blocked = tempDir.resolve("hosted-not-a-dir");
        Files.writeString(blocked, "blocked");
        HostedTrackStore store = new HostedTrackStore(blocked);
        SessionErrorHub hub = new SessionErrorHub();
        store.setSessionErrors(hub);
        RecordingSink sink = new RecordingSink();
        assertFalse(store.writable());
        SessionNoticePoster.flush(hub, true, sink);
        assertEquals(List.of(SessionErrorHub.SAVE_FAILED), sink.keys);
    }

    private Harness open(HostedHttpFixture server, Path tracks) throws Exception {
        Files.createDirectories(tracks);
        LocalTrackLibrary library = HostedTestSupport.newLibrary(tracks);
        RemoteHttpTransport transport = new RemoteHttpTransport();
        FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
        SessionErrorHub hub = new SessionErrorHub();
        HostedGenerationPort port = new HostedGenerationPort(
                transport,
                URI.create(server.baseUrl()),
                HostedTestSupport.TOKEN,
                tracks,
                library,
                clock,
                clock);
        port.setSessionErrors(hub);
        return new Harness(port, library, transport, clock, hub);
    }

    private record Harness(
            HostedGenerationPort port,
            LocalTrackLibrary library,
            RemoteHttpTransport transport,
            FakeHostedClock clock,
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
