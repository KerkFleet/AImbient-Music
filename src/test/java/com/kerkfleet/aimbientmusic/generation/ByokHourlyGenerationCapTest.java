package com.kerkfleet.aimbientmusic.generation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Rolling-hour BYOK generation cap. The clock and inner port are fakes, so
 * the hour can slide without waiting and no generation request is sent.
 */
class ByokHourlyGenerationCapTest {

    private static final long HOUR_MILLIS = TimeUnit.HOURS.toMillis(1);

    @TempDir
    Path tempDir;

    private YamlConfigurationManager configManager;

    @AfterEach
    void tearDown() {
        if (configManager != null) {
            configManager.shutdown();
        }
    }

    @Test
    @DisplayName("The 20th request in the rolling hour is sent and the 21st is not")
    void twentiethRequestIsSentAndTwentyFirstIsNot() {
        FakeClock clock = new FakeClock();
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = cap(inner, clock, ByokHourlyGenerationCap.DEFAULT_LIMIT);

        for (int i = 1; i <= 20; i++) {
            cap.requestAsync(request(), "req-" + i);
        }

        assertEquals(20, inner.requestIds.size());
        assertEquals("req-20", inner.requestIds.get(19));
        assertTrue(cap.capped());

        cap.requestAsync(request(), "req-21");

        assertEquals(List.of("req-21"), cap.drainRefusedRequestIds());
        assertEquals(20, inner.requestIds.size());
        assertFalse(inner.requestIds.contains("req-21"));
        assertTrue(cap.drainRefusedRequestIds().isEmpty());
    }

    @Test
    @DisplayName("A refused request is not counted")
    void refusedRequestIsNotCounted() {
        FakeClock clock = new FakeClock();
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = cap(inner, clock, 2);

        cap.requestAsync(request(), "a");
        cap.requestAsync(request(), "b");
        clock.advance(1_000L);
        cap.requestAsync(request(), "refused");

        assertEquals(List.of("a", "b"), inner.requestIds);
        assertEquals(List.of("refused"), cap.drainRefusedRequestIds());

        clock.setMillis(HOUR_MILLIS);
        cap.requestAsync(request(), "c");
        cap.requestAsync(request(), "d");
        cap.requestAsync(request(), "still-refused");

        assertEquals(List.of("a", "b", "c", "d"), inner.requestIds);
        assertEquals(List.of("still-refused"), cap.drainRefusedRequestIds());
    }

    @Test
    @DisplayName("Sending resumes after the rolling hour slides")
    void sendingResumesAfterTheHourSlides() {
        FakeClock clock = new FakeClock();
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = cap(inner, clock, 20);

        for (int i = 1; i <= 20; i++) {
            cap.requestAsync(request(), "early-" + i);
        }
        clock.advance(HOUR_MILLIS - 1L);
        cap.requestAsync(request(), "still-inside");
        assertEquals(20, inner.requestIds.size());
        assertTrue(cap.capped());

        clock.advance(1L);

        assertFalse(cap.capped());
        cap.requestAsync(request(), "after-hour");
        assertEquals(21, inner.requestIds.size());
        assertEquals("after-hour", inner.requestIds.get(20));
    }

    @Test
    @DisplayName("One expired forward lets one more request through")
    void partialWindowSlideAllowsOneMoreSend() {
        FakeClock clock = new FakeClock();
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = cap(inner, clock, 2);

        cap.requestAsync(request(), "first");
        clock.advance(1_000L);
        cap.requestAsync(request(), "second");
        cap.requestAsync(request(), "blocked");
        assertEquals(List.of("first", "second"), inner.requestIds);

        clock.setMillis(HOUR_MILLIS);
        assertFalse(cap.capped());
        cap.requestAsync(request(), "third");
        cap.requestAsync(request(), "fourth");

        assertEquals(List.of("first", "second", "third"), inner.requestIds);
        assertTrue(cap.capped());
        assertEquals(List.of("blocked", "fourth"), cap.drainRefusedRequestIds());
    }

    @Test
    @DisplayName("The capped flag follows the window and cannot be set by the caller")
    void cappedFlagFollowsTheWindow() {
        FakeClock clock = new FakeClock();
        ByokHourlyGenerationCap cap = cap(new FakeGeneration(), clock, 1);

        assertFalse(cap.capped());
        cap.requestAsync(request(), "only");
        assertTrue(cap.capped());
        clock.advance(HOUR_MILLIS);
        assertFalse(cap.capped());
    }

    @Test
    @DisplayName("Availability stays with the inner port while the cap is full")
    void availabilityStaysWithTheInnerPortWhileCapped() {
        FakeGeneration inner = new FakeGeneration();
        inner.availability = GenerationAvailability.AVAILABLE;
        ByokHourlyGenerationCap cap = cap(inner, new FakeClock(), 1);

        cap.requestAsync(request(), "only");

        assertTrue(cap.capped());
        assertEquals(GenerationAvailability.AVAILABLE, cap.availability());

        inner.availability = GenerationAvailability.UNAVAILABLE;
        assertEquals(GenerationAvailability.UNAVAILABLE, cap.availability());
    }

    @Test
    @DisplayName("Cancel is forwarded and does not free a counted request")
    void cancelDoesNotFreeACountedRequest() {
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = cap(inner, new FakeClock(), 1);

        cap.requestAsync(request(), "only");
        cap.cancel("only");
        cap.requestAsync(request(), "next");

        assertEquals(List.of("only"), inner.cancelled);
        assertEquals(List.of("only"), inner.requestIds);
        assertEquals(List.of("next"), cap.drainRefusedRequestIds());
    }

    @Test
    @DisplayName("Blank requests are not sent or counted")
    void blankRequestsAreNotCounted() {
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = cap(inner, new FakeClock(), 1);
        TrackRequest sample = request();

        cap.requestAsync(null, "missing-request");
        cap.requestAsync(sample, null);
        cap.requestAsync(sample, "  ");

        assertTrue(inner.requestIds.isEmpty());
        assertFalse(cap.capped());
        assertTrue(cap.drainRefusedRequestIds().isEmpty());

        cap.requestAsync(sample, "real");
        assertEquals(List.of("real"), inner.requestIds);
    }

    @Test
    @DisplayName("A negative cap reading uses the default of 20")
    void negativeCapUsesDefaultLimit() {
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = cap(inner, new FakeClock(), -5);

        for (int i = 1; i <= 20; i++) {
            cap.requestAsync(request(), "n-" + i);
        }
        cap.requestAsync(request(), "n-21");

        assertEquals(20, inner.requestIds.size());
        assertTrue(cap.capped());
    }

    @Test
    @DisplayName("Rebind keeps the rolling window on the new port")
    void rebindKeepsTheRollingWindow() {
        FakeClock clock = new FakeClock();
        FakeGeneration first = new FakeGeneration();
        FakeGeneration second = new FakeGeneration();
        ByokHourlyGenerationCap cap = cap(first, clock, 1);

        cap.requestAsync(request(), "one");
        cap.rebind(second);
        cap.requestAsync(request(), "two");

        assertEquals(List.of("one"), first.requestIds);
        assertTrue(second.requestIds.isEmpty());
        assertEquals(List.of("two"), cap.drainRefusedRequestIds());

        clock.advance(HOUR_MILLIS);
        cap.requestAsync(request(), "three");
        assertEquals(List.of("three"), second.requestIds);
    }

    @Test
    @DisplayName("A refused BYOK request does not leave generation stuck")
    void refusedRequestDoesNotLeaveGenerationStuck() {
        FakeClock clock = new FakeClock();
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = cap(inner, clock, 1);
        GenerationBudgetGate gate = new GenerationBudgetGate(
                cap,
                new Random(1L),
                () -> 100,
                () -> false);

        gate.requestAsync(request(), "first");
        assertEquals(List.of("first"), inner.requestIds);
        gate.complete("first");

        gate.requestAsync(request(), "refused");
        assertEquals(List.of("first"), inner.requestIds);
        assertTrue(gate.inFlight());

        clock.advance(HOUR_MILLIS);
        gate.requestAsync(request(), "blocked-while-in-flight");
        assertEquals(List.of("first"), inner.requestIds);

        for (String requestId : cap.drainRefusedRequestIds()) {
            gate.complete(requestId);
        }
        assertFalse(gate.inFlight());

        gate.requestAsync(request(), "after-release");
        assertEquals(List.of("first", "after-release"), inner.requestIds);
        assertTrue(gate.inFlight());
    }

    @Test
    @DisplayName("A zero cap sends nothing")
    void zeroCapSendsNothing() {
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = cap(inner, new FakeClock(), 0);

        assertTrue(cap.capped());
        cap.requestAsync(request(), "nope");

        assertTrue(inner.requestIds.isEmpty());
        assertEquals(List.of("nope"), cap.drainRefusedRequestIds());
    }

    @Test
    @DisplayName("Bundled defaults cap BYOK generations at 20 per rolling hour")
    void bundledDefaultsCapAtTwenty() throws IOException {
        assertEquals(20, MusicConfigDefaults.Connection.HOURLY_GENERATION_CAP.getDefaultValue());
        assertEquals(ByokHourlyGenerationCap.DEFAULT_LIMIT,
                MusicConfigDefaults.Connection.HOURLY_GENERATION_CAP.getDefaultValue());
        assertEquals("connection.stability.hourly_generation_cap",
                MusicConfigDefaults.Connection.HOURLY_GENERATION_CAP.getPath());

        String defaults = bundledDefaults();
        assertTrue(defaults.contains("hourly_generation_cap: 20"));
        assertFalse(defaults.contains("connection.stability.hourly_generation_cap"));

        configManager = newManager(tempDir.resolve("aimbient-music.yml"));
        assertEquals(20, configManager.getConfig(MusicConfigDefaults.Connection.HOURLY_GENERATION_CAP));
    }

    @Test
    @DisplayName("A YAML override changes how many requests are sent")
    void yamlOverrideChangesTheCap() throws IOException {
        Path configFile = tempDir.resolve("aimbient-music.yml");
        Files.writeString(configFile, """
                connection:
                  stability:
                    hourly_generation_cap: 2
                """);
        YamlConfigurationManager manager = newManager(configFile);
        configManager = manager;
        FakeClock clock = new FakeClock();
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = new ByokHourlyGenerationCap(
                inner,
                clock,
                () -> manager.getConfig(MusicConfigDefaults.Connection.HOURLY_GENERATION_CAP));

        cap.requestAsync(request(), "one");
        cap.requestAsync(request(), "two");
        cap.requestAsync(request(), "three");
        assertEquals(List.of("one", "two"), inner.requestIds);
        assertTrue(cap.capped());

        configManager.updateConfig(MusicConfigDefaults.Connection.HOURLY_GENERATION_CAP, Integer.valueOf(4));

        cap.requestAsync(request(), "four");
        cap.requestAsync(request(), "five");
        cap.requestAsync(request(), "six");

        assertEquals(List.of("one", "two", "four", "five"), inner.requestIds);
        assertEquals(4, configManager.getConfig(MusicConfigDefaults.Connection.HOURLY_GENERATION_CAP));
        assertTrue(cap.capped());
    }

    private static ByokHourlyGenerationCap cap(FakeGeneration inner, Clock clock, int limit) {
        return new ByokHourlyGenerationCap(inner, clock, () -> limit);
    }

    private YamlConfigurationManager newManager(Path configFile) throws IOException {
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        try (InputStream input = ByokHourlyGenerationCapTest.class.getResourceAsStream(
                "/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, defaultsFile);
        }
        return new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
    }

    private static String bundledDefaults() throws IOException {
        try (InputStream input = ByokHourlyGenerationCapTest.class.getResourceAsStream(
                "/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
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
        return new TrackRequest(context, TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static final class FakeGeneration implements GenerationPort {
        private GenerationAvailability availability = GenerationAvailability.AVAILABLE;
        private final List<String> requestIds = new ArrayList<>();
        private final List<String> cancelled = new ArrayList<>();

        @Override
        public GenerationAvailability availability() {
            return availability;
        }

        @Override
        public void requestAsync(TrackRequest request, String requestId) {
            requestIds.add(requestId);
        }

        @Override
        public void cancel(String requestId) {
            cancelled.add(requestId);
        }
    }

    private static final class FakeClock extends Clock {
        private long millis;

        void advance(long deltaMillis) {
            millis += deltaMillis;
        }

        void setMillis(long millis) {
            this.millis = millis;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis);
        }

        @Override
        public long millis() {
            return millis;
        }
    }
}
