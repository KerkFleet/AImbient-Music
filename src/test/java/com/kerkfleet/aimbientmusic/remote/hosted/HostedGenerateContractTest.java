package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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

import com.kerkfleet.aimbientmusic.contract.v1.ContractV1Codec;
import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.contract.v1.GenerateRequestV1;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.remote.RemoteBackoff;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Spec DW-11: hosted generate contract, SHA save, and error table.
 */
class HostedGenerateContractTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Generate request schema and EXTENDED example stay valid with the old buckets")
    void generateRequestAcceptsExtendedAndOldBuckets() throws Exception {
        String schema = Files.readString(
                Path.of("contracts/v1/generate-request.schema.json"), StandardCharsets.UTF_8);
        assertTrue(schema.contains("\"EXTENDED\""));
        GenerateRequestV1 extended = ContractV1Codec.parseGenerateRequest(
                HostedTestSupport.fixture("contracts/v1/examples/generate-request.extended.valid.json"));
        assertEquals("EXTENDED", extended.lengthBucket().name());
        for (String bucket : List.of("SHORT", "MEDIUM", "LONG")) {
            String body = HostedTestSupport.fixture(
                    "contracts/v1/examples/generate-request.canonical.valid.json")
                    .replace("\"SHORT\"", "\"" + bucket + "\"");
            assertEquals(bucket, ContractV1Codec.parseGenerateRequest(body).lengthBucket().name());
        }
    }

    @Test
    @DisplayName("Generate request matches the fixture and contains no prompt text")
    void generateRequestMatchesFixtureWithoutPrompt() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            byte[] ogg = HostedTestSupport.oggBytes();
            String sha = HostedTestSupport.sha256Hex(ogg);
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 200, HostedTestSupport.generateSuccessJson(server.url("/gen-abc123.ogg"), sha));
            server.bytes("/gen-abc123.ogg", 200, ogg);
            Harness harness = open(server);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-1");
                HostedTestSupport.await(harness.port, "req-1");
                String body = server.lastGenerateBody.get();
                Map<String, Object> actual = HostedTestSupport.parseObject(body);
                Map<String, Object> fixture = HostedTestSupport.parseObject(
                        HostedTestSupport.fixture("contracts/v1/examples/generate-request.canonical.valid.json"));
                assertEquals(fixture.get("schema_version"), actual.get("schema_version"));
                assertEquals(fixture.get("length_bucket"), actual.get("length_bucket"));
                assertEquals(fixture.get("loopable"), actual.get("loopable"));
                Map<String, Object> actualFingerprint = HostedTestSupport.parseObject(
                        com.kerkfleet.aimbientmusic.contract.v1.ContractJson.stringify(actual.get("fingerprint")));
                Map<String, Object> fixtureFingerprint = HostedTestSupport.parseObject(
                        com.kerkfleet.aimbientmusic.contract.v1.ContractJson.stringify(fixture.get("fingerprint")));
                assertEquals(fixtureFingerprint.get("dimension"), actualFingerprint.get("dimension"));
                assertEquals(fixtureFingerprint.get("biome"), actualFingerprint.get("biome"));
                assertEquals(fixtureFingerprint.get("time_of_day"), actualFingerprint.get("time_of_day"));
                assertEquals(fixtureFingerprint.get("weather"), actualFingerprint.get("weather"));
                assertEquals(fixtureFingerprint.get("activity"), actualFingerprint.get("activity"));
                assertEquals(fixtureFingerprint.get("structure_id"), actualFingerprint.get("structure_id"));
                assertEquals(
                        ContractV1Codec.writeGenerateRequest(
                                GenerateRequestV1.fromTrackRequest(HostedTestSupport.canonicalRequest()))
                                .replace("\n", "")
                                .replace(" ", ""),
                        body.replace("\n", "").replace(" ", ""));
                assertFalse(actual.containsKey("prompt"));
                assertFalse(AsciiText.lower(body).contains("prompt"));
                assertEquals("Bearer " + HostedTestSupport.TOKEN, server.lastGenerateAuthorization.get());
                assertNull(server.lastDownloadAuthorization.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Pre-signed generate download sends no Authorization header")
    void generateDownloadSendsNoAuthorization() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            byte[] ogg = HostedTestSupport.oggBytes();
            String sha = HostedTestSupport.sha256Hex(ogg);
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 200, HostedTestSupport.generateSuccessJson(server.url("/gen-abc123.ogg"), sha));
            server.bytes("/gen-abc123.ogg", 200, ogg);
            Harness harness = open(server);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-cdn");
                HostedTestSupport.await(harness.port, "req-cdn");
                assertEquals("Bearer " + HostedTestSupport.TOKEN, server.lastGenerateAuthorization.get());
                assertNull(server.lastDownloadAuthorization.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("200 and 201 parse, verify SHA, and save permanently")
    void successSavesVerifiedTrack() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            byte[] ogg = HostedTestSupport.oggBytes();
            String sha = HostedTestSupport.sha256Hex(ogg);
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.on("/v1/generate", exchange -> HostedHttpFixture.write(
                    exchange,
                    201,
                    "application/json",
                    HostedHttpFixture.utf8(HostedTestSupport.generateSuccessJson(
                            server.url("/gen-abc123.ogg"), sha)),
                    null));
            server.bytes("/gen-abc123.ogg", 200, ogg);
            Harness harness = open(server);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-201");
                HostedTestSupport.await(harness.port, "req-201");
                Path audio = harness.tracks.resolve("gen-abc123.ogg");
                Path sidecar = harness.tracks.resolve("gen-abc123.json");
                assertTrue(Files.isRegularFile(audio));
                assertTrue(Files.isRegularFile(sidecar));
                assertEquals(sha, HostedTestSupport.sha256Hex(Files.readAllBytes(audio)));
                String sidecarJson = Files.readString(sidecar, StandardCharsets.UTF_8);
                assertTrue(sidecarJson.contains("minecraft:cherry_grove"));
                assertTrue(sidecarJson.contains("biomeId"));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("SHA mismatch discards the download")
    void shaMismatchDoesNotSave() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            byte[] ogg = HostedTestSupport.oggBytes();
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 200, HostedTestSupport.generateSuccessJson(
                    server.url("/gen-abc123.ogg"),
                    "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"));
            server.bytes("/gen-abc123.ogg", 200, ogg);
            Harness harness = open(server);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-sha");
                HostedTestSupport.await(harness.port, "req-sha");
                assertFalse(Files.exists(harness.tracks.resolve("gen-abc123.ogg")));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Missing or blank sha256 is rejected without download or tracks/ write")
    void missingSha256DoesNotDownloadOrSave() throws Exception {
        assertRejectedWithoutSave(HostedTestSupport.generateSuccessJson(
                "http://127.0.0.1/gen-abc123.ogg", "").replace(
                "\"download_url\": \"http://127.0.0.1/gen-abc123.ogg\"",
                "\"download_url\": \"DOWNLOAD_URL\""), "req-blank-sha");
        String omitted = """
                {
                  "schema_version": 1,
                  "track_id": "gen-abc123",
                  "download_url": "DOWNLOAD_URL",
                  "duration_sec": 58.2,
                  "length_bucket": "SHORT",
                  "loopable": true,
                  "fingerprint": {
                    "schema_version": 1,
                    "dimension": "minecraft:overworld",
                    "biome": "minecraft:cherry_grove",
                    "biome_tags": ["minecraft:is_overworld", "aimbientmusic:forest"],
                    "underground": false,
                    "time_of_day": "dusk",
                    "weather": "clear",
                    "activity": "exploring",
                    "in_combat": false,
                    "boss": false,
                    "structure_id": null
                  },
                  "credits_remaining": 41
                }
                """;
        assertRejectedWithoutSave(omitted, "req-missing-sha");
    }

    private void assertRejectedWithoutSave(String generateBodyTemplate, String requestId) throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            byte[] ogg = HostedTestSupport.oggBytes();
            String body = generateBodyTemplate.replace("DOWNLOAD_URL", server.url("/gen-abc123.ogg"))
                    .replace("http://127.0.0.1/gen-abc123.ogg", server.url("/gen-abc123.ogg"));
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 200, body);
            server.bytes("/gen-abc123.ogg", 200, ogg);
            Harness harness = open(server);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), requestId);
                HostedTestSupport.await(harness.port, requestId);
                assertEquals(1, server.generateRequests.get());
                assertEquals(0, server.downloadRequests.get());
                assertFalse(Files.exists(harness.tracks.resolve("gen-abc123.ogg")));
                assertFalse(Files.exists(harness.tracks.resolve("gen-abc123.json")));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("401 marks generation unavailable and treats the account as free")
    void generateUnauthorizedTreatsAccountAsFree() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 401, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.invalid-token.valid.json"));
            Harness harness = open(server);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-401");
                HostedTestSupport.await(harness.port, "req-401");
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                assertEquals("account token invalid", harness.port.statusLine());
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-401-again");
                assertEquals(1, server.generateRequests.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("402 clamps generation for insufficient credits and spend cap")
    void paymentRequiredClampsGeneration() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.on("/v1/account/status", exchange -> {
                String body = server.generateRequests.get() > 0
                        ? """
                                {
                                  "schema_version": 1,
                                  "tier": "LIBRARY_PASS",
                                  "generation_allowed": true,
                                  "credits_remaining": 0,
                                  "catalog_url": "%s"
                                }
                                """.formatted(server.url("/pass.json"))
                        : HostedTestSupport.libraryPassStatus(server.url("/pass.json"));
                HostedHttpFixture.write(exchange, 200, "application/json", HostedHttpFixture.utf8(body), null);
            });
            server.json("/v1/generate", 402, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.insufficient-credits.valid.json"));
            Harness harness = open(server);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-402");
                HostedTestSupport.await(harness.port, "req-402");
                harness.port.accounts().refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(0, harness.port.effectiveGenerationFrequency(100));
                assertEquals("insufficient credits", harness.port.statusLine());
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-402-again");
                assertEquals(1, server.generateRequests.get());
                assertTrue(server.statusRequests.get() >= 2);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("402 spend_cap_reached clamps generation")
    void spendCapClampsGeneration() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.on("/v1/account/status", exchange -> {
                String body = server.generateRequests.get() > 0
                        ? """
                                {
                                  "schema_version": 1,
                                  "tier": "LIBRARY_PASS",
                                  "generation_allowed": false,
                                  "credits_remaining": 4,
                                  "catalog_url": "%s"
                                }
                                """.formatted(server.url("/pass.json"))
                        : HostedTestSupport.libraryPassStatus(server.url("/pass.json"));
                HostedHttpFixture.write(exchange, 200, "application/json", HostedHttpFixture.utf8(body), null);
            });
            server.json("/v1/generate", 402, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.spend-cap.valid.json"));
            Harness harness = open(server);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-cap");
                HostedTestSupport.await(harness.port, "req-cap");
                harness.port.accounts().refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(0, harness.port.effectiveGenerationFrequency(100));
                assertEquals("spend cap reached", harness.port.statusLine());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("429 honors Retry-After and does not retry before then")
    void rateLimitedHonorsRetryAfter() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 429, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.rate-limited.valid.json"), "5");
            Harness harness = open(server);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-429");
                HostedTestSupport.await(harness.port, "req-429");
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-429-early");
                assertEquals(1, server.generateRequests.get());
                harness.clock.advanceMillis(4_999L);
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-429-still-early");
                assertEquals(1, server.generateRequests.get());
                harness.clock.advanceMillis(1L);
                server.json("/v1/generate", 503, HostedTestSupport.fixture(
                        "contracts/v1/examples/error.provider-unavailable.valid.json"));
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-429-later");
                HostedTestSupport.await(harness.port, "req-429-later");
                assertEquals(2, server.generateRequests.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("503 backs off and leaves library playback available")
    void providerUnavailableBacksOff() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 503, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.provider-unavailable.valid.json"));
            Harness harness = open(server);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-503");
                HostedTestSupport.await(harness.port, "req-503");
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-503-early");
                assertEquals(1, server.generateRequests.get());
                harness.clock.advanceMillis(RemoteBackoff.INITIAL_DELAY_MS);
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-503-later");
                HostedTestSupport.await(harness.port, "req-503-later");
                assertEquals(2, server.generateRequests.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Hosted generate request does not start HTTP on the caller thread")
    void generateDoesNotStartHttpOnCallerThread() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            byte[] ogg = HostedTestSupport.oggBytes();
            String sha = HostedTestSupport.sha256Hex(ogg);
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 200, HostedTestSupport.generateSuccessJson(server.url("/gen-abc123.ogg"), sha));
            server.bytes("/gen-abc123.ogg", 200, ogg);
            Harness harness = open(server);
            ThreadCapture capture = ThreadCapture.attach(RemoteHttpTransport.class);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                capture.clear();
                String caller = Thread.currentThread().getName();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-thread");
                HostedTestSupport.await(harness.port, "req-thread");
                List<String> threads = capture.remoteHttpThreads();
                assertFalse(threads.isEmpty(), "expected Remote GET or Remote POST debug lines");
                for (String thread : threads) {
                    assertFalse(caller.equals(thread),
                            "hosted generate HTTP must not start on the caller thread, saw " + thread);
                    assertTrue(thread.startsWith("aimbient-remote-"),
                            "hosted generate HTTP must run on the remote executor, saw " + thread);
                }
            } finally {
                capture.close();
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Cancel stops an in-flight hosted generate request")
    void cancelStopsInFlightGenerate() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            byte[] ogg = HostedTestSupport.oggBytes();
            String sha = HostedTestSupport.sha256Hex(ogg);
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 200, HostedTestSupport.generateSuccessJson(server.url("/gen-abc123.ogg"), sha));
            server.bytes("/gen-abc123.ogg", 200, ogg);
            Harness harness = open(server);
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-cancel");
                harness.port.cancel("req-cancel");
                assertTrue(harness.port.await("req-cancel", 5, TimeUnit.SECONDS));
            } finally {
                harness.close();
            }
        }
    }

    private Harness open(HostedHttpFixture server) throws Exception {
        Path tracks = tempDir.resolve("tracks");
        LocalTrackLibrary library = HostedTestSupport.newLibrary(tracks);
        RemoteHttpTransport transport = new RemoteHttpTransport();
        FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
        HostedGenerationPort port = new HostedGenerationPort(
                transport,
                URI.create(server.baseUrl()),
                HostedTestSupport.TOKEN,
                tracks,
                library,
                clock,
                clock);
        return new Harness(port, library, transport, clock, tracks);
    }

    private record Harness(
            HostedGenerationPort port,
            LocalTrackLibrary library,
            RemoteHttpTransport transport,
            FakeHostedClock clock,
            Path tracks) {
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
            super("aimbient-hosted-generate-thread-capture", null, null, true, Property.EMPTY_ARRAY);
            this.logger = logger;
            this.previous = logger.getLevel();
            start();
            logger.addAppender(this);
            logger.setLevel(Level.DEBUG);
        }

        static ThreadCapture attach(Class<?> type) {
            return new ThreadCapture((Logger) LogManager.getLogger(type));
        }

        synchronized void clear() {
            threads.clear();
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
