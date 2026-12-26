package com.kerkfleet.aimbientmusic.remote.stability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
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
    private static final String DUMMY_KEY = "stability-dummy-key-9f3c7a";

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
                assertEquals(1, server.polls.get());
                assertEquals(StabilityUris.STABLE_AUDIO_3_TEXT_TO_AUDIO_PATH, server.lastPostPath.get());
                assertEquals("Bearer " + KEY, server.lastAuthorization.get());
                assertEquals("audio/*", server.lastAccept.get());
                assertTrue(server.lastContentType.get().startsWith("multipart/form-data"));
                String body = server.lastBody.get();
                assertTrue(body.contains("name=\"model\""));
                assertTrue(body.contains("stable-audio-3"));
                assertFalse(body.contains("stable-audio-2.5"));
                assertTrue(body.contains("name=\"output_format\""));
                assertTrue(body.contains("wav"));
                assertTrue(body.contains("name=\"duration\""));
                int duration = durationFromBody(body);
                assertTrue(duration >= 90 && duration <= 149, "MEDIUM duration " + duration);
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
    @DisplayName("SHORT and LONG buckets send durations inside the continuous ranges")
    void bucketDurationsMatchSpec() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(server, KEY);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "short");
                await(harness.port, "short");
                int shortDuration = durationFromBody(server.lastBody.get());
                assertTrue(shortDuration >= 45 && shortDuration <= 89, "SHORT duration " + shortDuration);
                harness.port.requestAsync(request(TrackLengthBucket.LONG, false), "long");
                await(harness.port, "long");
                int longDuration = durationFromBody(server.lastBody.get());
                assertTrue(longDuration >= 150 && longDuration <= 239, "LONG duration " + longDuration);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Seeded duration draws stay inside the bucket, vary, and repeat")
    void seededDurationDrawsStayInsideBucketVaryAndRepeat() {
        Random first = new Random(20261226L);
        Random second = new Random(20261226L);
        for (TrackLengthBucket bucket : TrackLengthBucket.values()) {
            List<Integer> drawsA = new ArrayList<>();
            List<Integer> drawsB = new ArrayList<>();
            for (int i = 0; i < 48; i++) {
                drawsA.add(StabilityGenerationPort.drawDurationSeconds(bucket, first));
                drawsB.add(StabilityGenerationPort.drawDurationSeconds(bucket, second));
            }
            assertEquals(drawsA, drawsB);
            assertTrue(new HashSet<>(drawsA).size() > 1, bucket + " draws did not vary");
            for (int duration : drawsA) {
                assertTrue(
                        duration >= bucket.drawMinSeconds() && duration <= bucket.drawMaxSeconds(),
                        bucket + " duration " + duration);
                if (bucket != TrackLengthBucket.EXTENDED) {
                    assertTrue(duration < bucket.drawMaxSeconds() + 1);
                }
            }
        }
        Random extendedRng = new Random(7L);
        boolean sawNotOneTwenty = false;
        for (int i = 0; i < 24; i++) {
            StabilityGenerationPort.DurationTarget target = StabilityGenerationPort.durationTarget(
                    TrackLengthBucket.EXTENDED, extendedRng, StabilityUris.MODEL_STABLE_AUDIO_3);
            assertTrue(target.durationSeconds() >= 240 && target.durationSeconds() <= 330);
            assertEquals(TrackLengthBucket.EXTENDED, target.recordedBucket());
            if (target.durationSeconds() != 120) {
                sawNotOneTwenty = true;
            }
        }
        assertTrue(sawNotOneTwenty, "EXTENDED must not fall back to 120 seconds");
    }

    @Test
    @DisplayName("Stable Audio 2.5 clamps targets to 180 seconds and records LONG")
    void stableAudio25ClampsAndRecordsLong() {
        Random rng = new Random(11L);
        for (int i = 0; i < 40; i++) {
            StabilityGenerationPort.DurationTarget extended = StabilityGenerationPort.durationTarget(
                    TrackLengthBucket.EXTENDED, rng, StabilityUris.MODEL_STABLE_AUDIO_2_5);
            assertTrue(extended.durationSeconds() <= 180);
            assertEquals(TrackLengthBucket.LONG, extended.recordedBucket());
            StabilityGenerationPort.DurationTarget longTarget = StabilityGenerationPort.durationTarget(
                    TrackLengthBucket.LONG, rng, StabilityUris.MODEL_STABLE_AUDIO_2_5);
            assertTrue(longTarget.durationSeconds() <= 180);
            assertEquals(TrackLengthBucket.LONG, longTarget.recordedBucket());
        }
        Random sa3 = new Random(13L);
        for (TrackLengthBucket bucket : TrackLengthBucket.values()) {
            for (int i = 0; i < 16; i++) {
                StabilityGenerationPort.DurationTarget target = StabilityGenerationPort.durationTarget(
                        bucket, sa3, StabilityUris.MODEL_STABLE_AUDIO_3);
                assertTrue(target.durationSeconds() >= bucket.drawMinSeconds());
                assertTrue(target.durationSeconds() <= bucket.drawMaxSeconds());
                assertEquals(bucket, target.recordedBucket());
            }
        }
    }

    @Test
    @DisplayName("Stable Audio 2.5 EXTENDED save records LONG in the sidecar and library")
    void stableAudio25ExtendedSaveRecordsLong() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.stableAudio25(SyntheticWav.bytes(400L));
            Harness harness = open(
                    server,
                    KEY,
                    StabilityUris.MODEL_STABLE_AUDIO_2_5,
                    new FakePollClock(),
                    null,
                    new Random(21L));
            try {
                harness.port.requestAsync(request(TrackLengthBucket.EXTENDED, false), "ext-25");
                assertTrue(harness.port.await("ext-25", 15, TimeUnit.SECONDS));
                int duration = durationFromBody(server.lastBody.get());
                assertTrue(duration <= 180, "clamped duration " + duration);
                Path saved = onlyWav(harness.tracks);
                Path sidecar = harness.tracks.resolve(strip(saved) + ".json");
                String sidecarJson = Files.readString(sidecar);
                assertTrue(sidecarJson.contains("\"bucket\""));
                assertTrue(sidecarJson.contains("LONG"));
                LibraryTrack indexed = harness.library.findTrack(strip(saved)).orElseThrow();
                assertEquals(TrackLengthBucket.LONG, indexed.bucket());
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
    @DisplayName("Default Stable Audio 3 posts, polls 202, then saves one WAV from 200")
    void stableAudio3PollsThenSavesOneWav() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            byte[] wav = SyntheticWav.bytes(52_000L);
            server.wav(200, wav);
            server.leadingPollStatuses(202);
            FakePollClock clock = new FakePollClock();
            Harness harness = open(server, KEY, StabilityUris.MODEL_STABLE_AUDIO_3, clock);
            ThreadCapture backoff = ThreadCapture.attach(StabilityGenerationPort.class);
            ThreadCapture http = ThreadCapture.attach(RemoteHttpTransport.class);
            try {
                String caller = Thread.currentThread().getName();
                harness.port.requestAsync(request(TrackLengthBucket.MEDIUM, false), "sa3");
                assertTrue(harness.port.await("sa3", 15, TimeUnit.SECONDS));
                assertEquals(List.of(
                        "POST " + StabilityUris.STABLE_AUDIO_3_TEXT_TO_AUDIO_PATH,
                        "GET " + StabilityHttpFixture.RESULT_PATH,
                        "GET " + StabilityHttpFixture.RESULT_PATH), server.calls);
                assertEquals(1, server.requests.get());
                assertEquals(2, server.polls.get());
                assertEquals("Bearer " + KEY, server.pollAuthorization.get());
                assertEquals("audio/*", server.pollAccept.get());
                String body = server.lastBody.get();
                assertTrue(body.contains("name=\"model\""));
                assertTrue(body.contains("stable-audio-3"));
                assertFalse(body.contains("stable-audio-2.5"));
                assertEquals(StabilityGenerationPort.POLL_INITIAL_BACKOFF_MILLIS, clock.millis());
                Path saved = onlyWav(harness.tracks);
                assertEquals(52_000L, WavPcmHeader.parse(saved).durationMillis());
                assertOffCaller(backoff.remoteHttpThreads(), caller);
                assertOffCaller(http.remoteHttpThreads(), caller);
            } finally {
                backoff.close();
                http.close();
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Stable Audio 3 poll timeout is a generation failure")
    void pollTimeoutIsAGenerationFailure() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            server.pollInProgressForever();
            FakePollClock clock = new FakePollClock();
            Harness harness = open(server, KEY, StabilityUris.MODEL_STABLE_AUDIO_3, clock);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "sa3-timeout");
                assertTrue(harness.port.await("sa3-timeout", 30, TimeUnit.SECONDS));
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                assertEquals(StabilityGenerationPort.POLL_TIMEOUT_MILLIS, clock.millis());
                assertTrue(server.polls.get() > 1);
                assertNoWav(harness.tracks);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Stable Audio 3 poll error is a generation failure")
    void pollErrorIsAGenerationFailure() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            server.leadingPollStatuses(500);
            FakePollClock clock = new FakePollClock();
            Harness harness = open(server, KEY, StabilityUris.MODEL_STABLE_AUDIO_3, clock);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "sa3-error");
                assertTrue(harness.port.await("sa3-error", 15, TimeUnit.SECONDS));
                assertEquals(1, server.requests.get());
                assertEquals(1, server.polls.get());
                assertEquals(0L, clock.millis());
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                assertNoWav(harness.tracks);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Stable Audio 3 poll auth failure makes the session unavailable")
    void pollAuthFailureMakesSessionUnavailable() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            server.leadingPollStatuses(401);
            Harness harness = open(server, KEY, StabilityUris.MODEL_STABLE_AUDIO_3, new FakePollClock());
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "sa3-auth");
                assertTrue(harness.port.await("sa3-auth", 15, TimeUnit.SECONDS));
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                assertTrue(harness.port.paused());
                assertEquals(1, server.polls.get());
                assertNoWav(harness.tracks);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Configured Stable Audio 2.5 keeps the single text-to-audio response")
    void stableAudio25KeepsSynchronousResponse() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            byte[] wav = SyntheticWav.bytes(400L);
            server.stableAudio25(wav);
            FakePollClock clock = new FakePollClock();
            Harness harness = open(server, KEY, StabilityUris.MODEL_STABLE_AUDIO_2_5, clock);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.MEDIUM, false), "sa25");
                assertTrue(harness.port.await("sa25", 15, TimeUnit.SECONDS));
                assertEquals(List.of("POST " + StabilityUris.TEXT_TO_AUDIO_PATH), server.calls);
                assertEquals(1, server.requests.get());
                assertEquals(0, server.polls.get());
                assertEquals(0, server.otherRequests.get());
                String body = server.lastBody.get();
                assertTrue(body.contains("stable-audio-2.5"));
                assertFalse(body.contains("stable-audio-3"));
                assertEquals(0L, clock.millis());
                assertEquals(400L, WavPcmHeader.parse(onlyWav(harness.tracks)).durationMillis());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Debug logging records the Stable Audio 3 request without the key or headers")
    void debugLoggingRecordsStableAudio3Request() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start();
                LogCapture portLogs = LogCapture.attach(StabilityGenerationPort.class);
                LogCapture transportLogs = LogCapture.attach(RemoteHttpTransport.class)) {
            byte[] wav = SyntheticWav.bytes(400L);
            server.wav(200, wav);
            server.leadingPollStatuses(202);
            TrackRequest request = request(TrackLengthBucket.SHORT, false);
            String prompt = ContextPromptBuilder.build(request);
            Harness harness = open(
                    server,
                    DUMMY_KEY,
                    StabilityUris.MODEL_STABLE_AUDIO_3,
                    new FakePollClock(),
                    logging(true));
            try {
                harness.port.requestAsync(request, "debug-sa3");
                assertTrue(harness.port.await("debug-sa3", 15, TimeUnit.SECONDS));
                assertEquals(1, server.requests.get());
                assertTrue(server.polls.get() >= 1);
                assertEquals("Bearer " + DUMMY_KEY, server.lastAuthorization.get());
                assertEquals("Bearer " + DUMMY_KEY, server.pollAuthorization.get());
                assertTrue(server.lastBody.get().contains(prompt));
                assertTrue(server.lastBody.get().contains("stable-audio-3"));
                assertLoggedRequestInRange(
                        portLogs, 45, 89, StabilityUris.MODEL_STABLE_AUDIO_3, prompt);
                assertSecretsAbsent(portLogs.joined() + "\n" + transportLogs.joined(), server);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Debug logging records a configured stable-audio-2.5 request without the key or headers")
    void debugLoggingRecordsStableAudio25Request() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start();
                LogCapture portLogs = LogCapture.attach(StabilityGenerationPort.class);
                LogCapture transportLogs = LogCapture.attach(RemoteHttpTransport.class)) {
            server.stableAudio25(SyntheticWav.bytes(400L));
            TrackRequest request = request(TrackLengthBucket.LONG, false);
            String prompt = ContextPromptBuilder.build(request);
            Harness harness = open(
                    server,
                    DUMMY_KEY,
                    StabilityUris.MODEL_STABLE_AUDIO_2_5,
                    new FakePollClock(),
                    logging(true));
            try {
                harness.port.requestAsync(request, "debug-sa25");
                assertTrue(harness.port.await("debug-sa25", 15, TimeUnit.SECONDS));
                assertEquals(List.of("POST " + StabilityUris.TEXT_TO_AUDIO_PATH), server.calls);
                assertEquals(0, server.polls.get());
                assertEquals("Bearer " + DUMMY_KEY, server.lastAuthorization.get());
                assertTrue(server.lastBody.get().contains(prompt));
                assertTrue(server.lastBody.get().contains("stable-audio-2.5"));
                assertLoggedRequestInRange(
                        portLogs, 150, 180, StabilityUris.MODEL_STABLE_AUDIO_2_5, prompt);
                assertSecretsAbsent(portLogs.joined() + "\n" + transportLogs.joined(), server);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Debug logging off omits duration, model, and the resolved prompt")
    void debugLoggingOffOmitsPromptFields() throws Exception {
        assertPromptFieldsOmitted(StabilityUris.MODEL_STABLE_AUDIO_3, TrackLengthBucket.MEDIUM);
        assertPromptFieldsOmitted(StabilityUris.MODEL_STABLE_AUDIO_2_5, TrackLengthBucket.SHORT);
    }

    @Test
    @DisplayName("Two consecutive BYOK failures pause generation for the rest of the session")
    void twoConsecutiveFailuresPauseByokForTheSession() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            server.leadingPollStatuses(500);
            Harness harness = open(server, KEY, StabilityUris.MODEL_STABLE_AUDIO_3, new FakePollClock());
            try {
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "fail-1");
                await(harness.port, "fail-1");
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                assertFalse(harness.port.paused());
                assertEquals(1, server.requests.get());
                server.wav(200, "not-a-wav".getBytes(StandardCharsets.UTF_8));
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "fail-2");
                await(harness.port, "fail-2");
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                assertTrue(harness.port.paused());
                int requestsAfterPause = server.requests.get();
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "fail-3");
                await(harness.port, "fail-3");
                assertEquals(requestsAfterPause, server.requests.get());
                assertNoWav(harness.tracks);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("A successful BYOK save resets the consecutive failure count")
    void successBetweenFailuresResetsTheCount() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            server.leadingPollStatuses(500);
            Harness harness = open(server, KEY, StabilityUris.MODEL_STABLE_AUDIO_3, new FakePollClock());
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "reset-fail-1");
                await(harness.port, "reset-fail-1");
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                server.wav(200, SyntheticWav.bytes(400L));
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "reset-ok");
                await(harness.port, "reset-ok");
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                assertFalse(harness.port.paused());
                onlyWav(harness.tracks);
                server.leadingPollStatuses(500);
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "reset-fail-2");
                await(harness.port, "reset-fail-2");
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                server.leadingPollStatuses(500);
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "reset-fail-3");
                await(harness.port, "reset-fail-3");
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                assertTrue(harness.port.paused());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Disk write failures count toward the consecutive BYOK pause")
    void diskWriteFailuresPauseAfterTwo() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            Harness harness = open(server, KEY);
            Set<PosixFilePermission> writable = Files.getPosixFilePermissions(harness.tracks);
            try {
                Files.setPosixFilePermissions(harness.tracks, readOnlyDirectory());
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "disk-1");
                await(harness.port, "disk-1");
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "disk-2");
                await(harness.port, "disk-2");
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                assertTrue(harness.port.paused());
                int requestsAfterPause = server.requests.get();
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "disk-3");
                await(harness.port, "disk-3");
                assertEquals(requestsAfterPause, server.requests.get());
                assertNoWav(harness.tracks);
            } finally {
                Files.setPosixFilePermissions(harness.tracks, writable);
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Full poll timeouts count toward the consecutive BYOK pause")
    void pollTimeoutsPauseAfterTwo() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(200L));
            server.pollInProgressForever();
            FakePollClock clock = new FakePollClock();
            Harness harness = open(server, KEY, StabilityUris.MODEL_STABLE_AUDIO_3, clock);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "timeout-1");
                assertTrue(harness.port.await("timeout-1", 30, TimeUnit.SECONDS));
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                assertEquals(StabilityGenerationPort.POLL_TIMEOUT_MILLIS, clock.millis());
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "timeout-2");
                assertTrue(harness.port.await("timeout-2", 30, TimeUnit.SECONDS));
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                assertTrue(harness.port.paused());
                int requestsAfterPause = server.requests.get();
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "timeout-3");
                await(harness.port, "timeout-3");
                assertEquals(requestsAfterPause, server.requests.get());
                assertNoWav(harness.tracks);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Oversized audio counts toward the consecutive BYOK pause")
    void oversizeThenNon2xxPauses() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            byte[] huge = new byte[RemoteLimits.AUDIO_MAX_BYTES + 1];
            server.wav(200, huge);
            Harness harness = open(server, KEY);
            try {
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "huge-1");
                assertTrue(harness.port.await("huge-1", 60, TimeUnit.SECONDS));
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                server.wav(200, SyntheticWav.bytes(200L));
                server.leadingPollStatuses(500);
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "huge-2");
                await(harness.port, "huge-2");
                assertEquals(GenerationAvailability.UNAVAILABLE, harness.port.availability());
                assertTrue(harness.port.paused());
                assertNoWav(harness.tracks);
            } finally {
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
                assertTrue(harness.port.paused());
                harness.port.requestAsync(request(TrackLengthBucket.SHORT, false), "deny-again-" + status);
                await(harness.port, "deny-again-" + status);
                assertEquals(1, server.requests.get());
            } finally {
                harness.close();
            }
        }
    }

    private void assertPromptFieldsOmitted(String model, TrackLengthBucket bucket) throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start();
                LogCapture portLogs = LogCapture.attach(StabilityGenerationPort.class);
                LogCapture transportLogs = LogCapture.attach(RemoteHttpTransport.class)) {
            if (StabilityUris.MODEL_STABLE_AUDIO_2_5.equals(model)) {
                server.stableAudio25(SyntheticWav.bytes(200L));
            } else {
                server.wav(200, SyntheticWav.bytes(200L));
            }
            TrackRequest request = request(bucket, false);
            String prompt = ContextPromptBuilder.build(request);
            Harness harness = open(server, DUMMY_KEY, model, new FakePollClock(), logging(false));
            try {
                harness.port.requestAsync(request, "debug-off");
                assertTrue(harness.port.await("debug-off", 15, TimeUnit.SECONDS));
                assertEquals(1, server.requests.get());
                assertTrue(server.lastBody.get().contains(prompt));
                String captured = portLogs.joined() + "\n" + transportLogs.joined();
                assertTrue(promptLogs(portLogs).isEmpty());
                assertFalse(captured.contains(prompt));
                assertFalse(captured.contains("duration="));
                assertFalse(captured.contains("model="));
                assertFalse(captured.contains(model));
                assertSecretsAbsent(captured, server);
            } finally {
                harness.close();
            }
        }
    }

    private Harness open(StabilityHttpFixture server, String key) throws Exception {
        return open(server, key, StabilityUris.MODEL_STABLE_AUDIO_3, null, null);
    }

    private Harness open(
            StabilityHttpFixture server,
            String key,
            String model,
            StabilityPollClock clock) throws Exception {
        return open(server, key, model, clock, null);
    }

    private Harness open(
            StabilityHttpFixture server,
            String key,
            String model,
            StabilityPollClock clock,
            IConfigurationManager configuration) throws Exception {
        return open(server, key, model, clock, configuration, new Random(1L));
    }

    private Harness open(
            StabilityHttpFixture server,
            String key,
            String model,
            StabilityPollClock clock,
            IConfigurationManager configuration,
            Random random) throws Exception {
        Path tracks = tempDir.resolve("tracks-" + key.hashCode() + "-" + server.baseUrl().hashCode());
        Files.createDirectories(tracks);
        LocalTrackLibrary library = new LocalTrackLibrary(tracks);
        library.scanNow();
        RemoteHttpTransport transport = new RemoteHttpTransport();
        StabilityPollClock pollClock = clock == null ? new FakePollClock() : clock;
        StabilityGenerationPort port = new StabilityGenerationPort(
                transport,
                URI.create(server.baseUrl()),
                key,
                tracks,
                library,
                null,
                model,
                pollClock,
                StabilityGenerationPort.POLL_TIMEOUT_MILLIS,
                configuration,
                random);
        return new Harness(tracks, library, transport, port);
    }

    private static IConfigurationManager logging(boolean enabled) {
        IConfigurationManager configuration = mock(IConfigurationManager.class);
        when(configuration.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(enabled);
        return configuration;
    }

    private static void assertLoggedRequestInRange(
            LogCapture logs, int minDuration, int maxDuration, String model, String prompt) {
        List<String> lines = promptLogs(logs);
        assertEquals(1, lines.size());
        String line = lines.get(0);
        assertTrue(line.startsWith("DEBUG:"));
        Matcher matcher = Pattern.compile("duration=(\\d+)").matcher(line);
        assertTrue(matcher.find(), line);
        int duration = Integer.parseInt(matcher.group(1));
        assertTrue(duration >= minDuration && duration <= maxDuration, "logged duration " + duration);
        assertTrue(line.contains("model=" + model));
        assertTrue(line.contains("prompt=" + prompt));
    }

    private static int durationFromBody(String body) {
        Matcher matcher = Pattern.compile("name=\"duration\"\\r\\n\\r\\n(\\d+)").matcher(body);
        assertTrue(matcher.find(), body);
        return Integer.parseInt(matcher.group(1));
    }

    private static List<String> promptLogs(LogCapture logs) {
        return logs.messages().stream()
                .filter(line -> line.contains("BYOK generation request"))
                .toList();
    }

    private static void assertSecretsAbsent(String captured, StabilityHttpFixture server) {
        assertFalse(captured.contains(DUMMY_KEY));
        assertFalse(captured.contains("Authorization"));
        assertFalse(captured.contains("Bearer"));
        assertFalse(captured.contains("Content-Type"));
        assertFalse(captured.contains("multipart/form-data"));
        assertFalse(captured.contains("audio/*"));
        String authorization = server.lastAuthorization.get();
        if (authorization != null) {
            assertFalse(captured.contains(authorization));
        }
        String contentType = server.lastContentType.get();
        if (contentType != null) {
            assertFalse(captured.contains(contentType));
        }
        String accept = server.lastAccept.get();
        if (accept != null) {
            assertFalse(captured.contains(accept));
        }
        String pollAuthorization = server.pollAuthorization.get();
        if (pollAuthorization != null) {
            assertFalse(captured.contains(pollAuthorization));
        }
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

    private static void assertOffCaller(List<String> threads, String caller) {
        assertFalse(threads.isEmpty());
        for (String thread : threads) {
            assertFalse(caller.equals(thread));
            assertTrue(thread.startsWith("aimbient-remote-"));
        }
    }

    private static void assertNoWav(Path tracks) throws Exception {
        try (Stream<Path> files = Files.list(tracks)) {
            assertEquals(0L, files.filter(StabilityGenerationPortTest::isWav).count());
        }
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

    private static Set<PosixFilePermission> readOnlyDirectory() {
        return EnumSet.of(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_EXECUTE,
                PosixFilePermission.GROUP_READ,
                PosixFilePermission.GROUP_EXECUTE,
                PosixFilePermission.OTHERS_READ,
                PosixFilePermission.OTHERS_EXECUTE);
    }

    private static String strip(Path wav) {
        Path fileName = wav.getFileName();
        String name = fileName == null ? "" : fileName.toString();
        return name.endsWith(".wav") ? name.substring(0, name.length() - 4) : name;
    }

    private static final class FakePollClock implements StabilityPollClock {
        private long now;

        @Override
        public long millis() {
            return now;
        }

        @Override
        public void sleep(long delayMillis) throws InterruptedException {
            if (Thread.interrupted()) {
                throw new InterruptedException("poll cancelled");
            }
            if (delayMillis > 0L) {
                now += delayMillis;
            }
        }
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
            if (message.startsWith("Remote GET") || message.startsWith("Remote POST")
                    || message.startsWith("Stability poll backoff")) {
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
