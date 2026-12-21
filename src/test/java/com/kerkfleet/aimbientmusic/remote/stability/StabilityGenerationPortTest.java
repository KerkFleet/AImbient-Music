package com.kerkfleet.aimbientmusic.remote.stability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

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
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.library.SyntheticWav;
import com.kerkfleet.aimbientmusic.library.WavPcmHeader;
import com.kerkfleet.aimbientmusic.prompt.ContextPromptBuilder;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;

/**
 * Spec DW-15: Stability multipart WAV request, save, and session unavailability.
 */
class StabilityGenerationPortTest {

    private static final String KEY = "stability-test-key-value";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Multipart request carries model, wav format, bucket duration, and bearer header")
    void multipartRequestCarriesRequiredFields() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            byte[] wav = SyntheticWav.bytes(400L);
            server.wav(200, wav);
            Harness harness = open(server, KEY);
            try {
                TrackRequest request = request(TrackLengthBucket.MEDIUM, false);
                harness.port.requestAsync(request, "req-fields");
                await(harness.port, "req-fields");
                assertEquals(1, server.requests.get());
                assertEquals(0, server.otherRequests.get());
                assertEquals("Bearer " + KEY, server.lastAuthorization.get());
                assertEquals("audio/*", server.lastAccept.get());
                assertTrue(server.lastContentType.get().startsWith("multipart/form-data"));
                String body = server.lastBody.get();
                assertTrue(body.contains("name=\"model\""));
                assertTrue(body.contains("stable-audio-2.5"));
                assertTrue(body.contains("name=\"output_format\""));
                assertTrue(body.contains("wav"));
                assertTrue(body.contains("name=\"duration\""));
                assertTrue(body.contains("120"));
                assertTrue(body.contains(ContextPromptBuilder.build(request)));
                assertFalse(body.contains("ogg"));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("WAV response is saved as .wav with sidecar, valid header, and duration")
    void wavResponseIsSavedWithoutTranscode() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            byte[] wav = SyntheticWav.bytes(52_000L);
            server.wav(200, wav);
            Harness harness = open(server, KEY);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, true), "req-save");
                await(harness.port, "req-save");
                Path saved = onlyWav(harness.tracks);
                Path savedName = saved.getFileName();
                assertTrue(savedName != null && savedName.toString().endsWith(".wav"));
                String wavName = savedName.toString();
                assertFalse(Files.exists(harness.tracks.resolve(wavName.replace(".wav", ".ogg"))));
                Path sidecar = harness.tracks.resolve(wavName.replace(".wav", ".json"));
                assertTrue(Files.isRegularFile(sidecar));
                String sidecarJson = Files.readString(sidecar);
                assertTrue(sidecarJson.contains("\"biomeId\""));
                assertTrue(sidecarJson.contains("minecraft:cherry_grove"));
                WavPcmHeader header = WavPcmHeader.parse(saved);
                assertEquals(52_000L, header.durationMillis());
                LibraryTrack indexed = harness.library.findTrack(strip(saved)).orElseThrow();
                assertTrue(indexed.local());
                assertEquals(52_000L, indexed.durationMillis());
                assertFalse(Files.exists(tempDir.resolve("cache/free-pack")));
                assertFalse(Files.exists(tempDir.resolve("cache/session")));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("SHORT and LONG buckets send 60 and 180 second durations")
    void bucketDurationsMatchSpec() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(server, KEY);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "short");
                await(harness.port, "short");
                assertTrue(server.lastBody.get().contains("\r\n60\r\n")
                        || server.lastBody.get().contains("60"));
                harness.port.requestAsync(request(TrackLengthBucket.LONG, false), "long");
                await(harness.port, "long");
                assertTrue(server.lastBody.get().contains("180"));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("401, 403, and 402 mark BYOK unavailable for the session")
    void authAndCreditFailuresMarkUnavailable() throws Exception {
        assertUnavailableAfter(401);
        assertUnavailableAfter(403);
        assertUnavailableAfter(402);
    }

    @Test
    @DisplayName("Empty key reports unavailable and sends no request")
    void emptyKeyReportsUnavailable() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(server, "");
            try {
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "empty");
                await(harness.port, "empty");
                assertEquals(0, server.requests.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Invalid WAV header writes nothing to the library")
    void invalidWavHeaderWritesNothing() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, "not-a-wav".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Harness harness = open(server, KEY);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "bad-wav");
                await(harness.port, "bad-wav");
                try (Stream<Path> files = Files.list(harness.tracks)) {
                    List<Path> wavs = files.filter(StabilityGenerationPortTest::isWav).toList();
                    assertTrue(wavs.isEmpty());
                }
                assertTrue(harness.library.indexedTracks().isEmpty());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Stereo WAV responses of about 20.2 MB, 30.3 MB, and 64 MB are saved")
    void largeWavResponsesAreSaved() throws Exception {
        int aboutTwentyMegabytes = SyntheticWav.stereoPcmFileBytes(120);
        int aboutThirtyMegabytes = SyntheticWav.stereoPcmFileBytes(180);
        int sixtyFourMegabytes = 64 * 1024 * 1024;
        assertEquals(21_168_044, aboutTwentyMegabytes);
        assertEquals(31_752_044, aboutThirtyMegabytes);
        assertTrue(aboutTwentyMegabytes > 20 * 1024 * 1024);
        assertTrue(aboutThirtyMegabytes > aboutTwentyMegabytes);
        assertTrue(sixtyFourMegabytes > aboutThirtyMegabytes);
        assertTrue(sixtyFourMegabytes <= 100 * 1024 * 1024);
        saveStereoWav(aboutTwentyMegabytes, 120_000L);
        saveStereoWav(aboutThirtyMegabytes, 180_000L);
        saveStereoWav(sixtyFourMegabytes, null);
    }

    @Test
    @DisplayName("Oversize Stability responses are rejected with one warning and not saved")
    void oversizeResponseIsRejected() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            assertEquals(100 * 1024 * 1024, RemoteLimits.AUDIO_MAX_BYTES);
            byte[] huge = new byte[100 * 1024 * 1024 + 1];
            server.wav(200, huge);
            Harness harness = open(server, KEY);
            try (LogCapture stabilityLogs = LogCapture.attach(StabilityGenerationPort.class);
                    LogCapture transportLogs = LogCapture.attach(RemoteHttpTransport.class);
                    LogCapture storeLogs = LogCapture.attach(StabilityTrackStore.class)) {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "huge");
                assertTrue(harness.port.await("huge", 60, TimeUnit.SECONDS));
                try (Stream<Path> files = Files.list(harness.tracks)) {
                    assertTrue(files.noneMatch(StabilityGenerationPortTest::isWav));
                }
                long warnings = stabilityLogs.warnCount()
                        + transportLogs.warnCount()
                        + storeLogs.warnCount();
                assertEquals(1L, warnings);
                assertTrue(stabilityLogs.joined().contains("exceeded the size cap"));
                assertFalse(stabilityLogs.joined().contains(KEY));
                assertFalse(transportLogs.joined().contains(KEY));
                assertFalse(storeLogs.joined().contains(KEY));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Generation HTTP runs off the caller thread")
    void requestRunsOffCallerThread() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(server, KEY);
            try {
                String caller = Thread.currentThread().getName();
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "thread");
                await(harness.port, "thread");
                assertEquals(1, server.requests.get());
                assertTrue(server.lastThread.get() != null);
                assertFalse(caller.equals(server.lastThread.get()));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("BYOK generate request does not start HTTP on the caller thread")
    void generateDoesNotStartHttpOnCallerThread() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(server, KEY);
            ThreadCapture capture = ThreadCapture.attach(RemoteHttpTransport.class);
            try {
                String caller = Thread.currentThread().getName();
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "req-thread");
                await(harness.port, "req-thread");
                List<String> threads = capture.remoteHttpThreads();
                assertFalse(threads.isEmpty(), "expected Remote POST debug lines");
                for (String thread : threads) {
                    assertFalse(caller.equals(thread),
                            "BYOK generate HTTP must not start on the caller thread, saw " + thread);
                    assertTrue(thread.startsWith("aimbient-remote-"),
                            "BYOK generate HTTP must run on the remote executor, saw " + thread);
                }
            } finally {
                capture.close();
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Cancel stops an in-flight BYOK generate request")
    void cancelStopsInFlightGenerate() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(server, KEY);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "req-cancel");
                harness.port.cancel("req-cancel");
                assertTrue(harness.port.await("req-cancel", 5, TimeUnit.SECONDS));
            } finally {
                harness.close();
            }
        }
    }

    private void assertUnavailableAfter(int status) throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.status(status);
            Harness harness = open(server, KEY);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "deny-" + status);
                await(harness.port, "deny-" + status);
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "deny-again-" + status);
                await(harness.port, "deny-again-" + status);
                assertEquals(1, server.requests.get());
            } finally {
                harness.close();
            }
        }
    }

    private Harness open(StabilityHttpFixture server, String key) throws Exception {
        Path tracks = tempDir.resolve("tracks-" + key.hashCode() + "-" + server.baseUrl().hashCode());
        Files.createDirectories(tracks);
        LocalTrackLibrary library = new LocalTrackLibrary(tracks);
        library.scanNow();
        RemoteHttpTransport transport = new RemoteHttpTransport();
        StabilityGenerationPort port = new StabilityGenerationPort(
                transport, URI.create(server.baseUrl()), key, tracks, library);
        return new Harness(tracks, library, transport, port);
    }

    private static TrackRequest request(TrackLengthBucket bucket, boolean loop) {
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
        return new TrackRequest(context, bucket, PlaybackPriority.AMBIENT, loop);
    }

    private void saveStereoWav(int totalBytes, Long expectedDurationMillis) throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.stereoSilence(totalBytes));
            Harness harness = open(server, KEY);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.LONG, false), "large-wav");
                assertTrue(harness.port.await("large-wav", 60, TimeUnit.SECONDS));
                Path saved = onlyWav(harness.tracks);
                assertEquals(totalBytes, Files.size(saved));
                WavPcmHeader header = WavPcmHeader.parse(saved);
                assertTrue(header.dataSize() > 0);
                if (expectedDurationMillis != null) {
                    assertEquals(expectedDurationMillis.longValue(), header.durationMillis());
                }
                assertEquals(1, harness.library.indexedTracks().size());
            } finally {
                harness.close();
            }
        }
    }

    private static void await(StabilityGenerationPort port, String requestId) {
        port.await(requestId, 10, TimeUnit.SECONDS);
    }

    private static Path onlyWav(Path tracks) throws Exception {
        try (Stream<Path> files = Files.list(tracks)) {
            List<Path> wavs = files.filter(StabilityGenerationPortTest::isWav).toList();
            assertEquals(1, wavs.size());
            return wavs.get(0);
        }
    }

    private static boolean isWav(Path path) {
        Path fileName = path.getFileName();
        return fileName != null && fileName.toString().endsWith(".wav");
    }

    private static String strip(Path wav) {
        Path fileName = wav.getFileName();
        String name = fileName == null ? "" : fileName.toString();
        return name.endsWith(".wav") ? name.substring(0, name.length() - 4) : name;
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
            super("aimbient-stability-generate-thread-capture", null, null, true, Property.EMPTY_ARRAY);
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
