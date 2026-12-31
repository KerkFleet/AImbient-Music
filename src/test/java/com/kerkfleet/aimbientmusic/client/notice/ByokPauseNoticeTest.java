package com.kerkfleet.aimbientmusic.client.notice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.generation.ByokHourlyGenerationCap;

/**
 * One client chat notice per BYOK hourly-cap or failure-breaker trip.
 * Uses a fake notice sink and a fake clock. No Minecraft chat and no
 * generation credits.
 */
class ByokPauseNoticeTest {

    private static final long HOUR_MILLIS = TimeUnit.HOURS.toMillis(1);

    @Test
    @DisplayName("Hourly cap trip posts exactly one notice; later ticks and retries add none")
    void hourlyCapTripPostsOneNotice() {
        FakeClock clock = new FakeClock();
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = new ByokHourlyGenerationCap(inner, clock, () -> 2);
        ByokPauseNotice notice = new ByokPauseNotice();
        RecordingSink sink = new RecordingSink();

        cap.requestAsync(request(), "req-1");
        notice.observe(cap.capped(), false, sink);
        assertTrue(sink.keys.isEmpty(), "the first request must not trip the cap");

        cap.requestAsync(request(), "req-2");
        assertTrue(cap.capped());
        notice.observe(cap.capped(), false, sink);
        assertEquals(List.of(ByokPauseNotice.HOURLY_CAP_KEY), sink.keys);

        cap.requestAsync(request(), "req-3");
        notice.observe(cap.capped(), false, sink);
        notice.observe(cap.capped(), false, sink);
        clock.advance(1_000L);
        notice.observe(cap.capped(), false, sink);
        assertEquals(1, sink.keys.size(), "later ticks and retries must not post another cap notice");
        assertEquals(2, inner.requestIds.size());
    }

    @Test
    @DisplayName("After the rolling hour slides, a new cap trip still posts nothing in the same game session")
    void newHourlyCapTripDoesNotPostAgain() {
        FakeClock clock = new FakeClock();
        FakeGeneration inner = new FakeGeneration();
        ByokHourlyGenerationCap cap = new ByokHourlyGenerationCap(inner, clock, () -> 1);
        ByokPauseNotice notice = new ByokPauseNotice();
        RecordingSink sink = new RecordingSink();

        cap.requestAsync(request(), "req-1");
        notice.observe(cap.capped(), false, sink);
        assertEquals(List.of(ByokPauseNotice.HOURLY_CAP_KEY), sink.keys);

        clock.advance(HOUR_MILLIS);
        assertFalse(cap.capped());
        notice.observe(cap.capped(), false, sink);
        assertEquals(1, sink.keys.size());

        cap.requestAsync(request(), "req-2");
        notice.observe(cap.capped(), false, sink);
        assertEquals(List.of(ByokPauseNotice.HOURLY_CAP_KEY), sink.keys);
    }

    @Test
    @DisplayName("Failure breaker trip posts exactly one notice; later ticks and retries add none")
    void failureBreakerTripPostsOneNotice() {
        ByokPauseNotice notice = new ByokPauseNotice();
        RecordingSink sink = new RecordingSink();

        notice.observe(false, false, sink);
        assertTrue(sink.keys.isEmpty());

        notice.observe(false, true, sink);
        assertEquals(List.of(ByokPauseNotice.PAUSED_KEY), sink.keys);

        notice.observe(false, true, sink);
        notice.observe(false, true, sink);
        assertEquals(1, sink.keys.size(), "later ticks and retries must not post another pause notice");
    }

    @Test
    @DisplayName("A game-session reset allows one notice on the next trip")
    void sessionResetAllowsANewNotice() {
        ByokPauseNotice notice = new ByokPauseNotice();
        RecordingSink sink = new RecordingSink();

        notice.observe(true, true, sink);
        assertEquals(List.of(ByokPauseNotice.HOURLY_CAP_KEY, ByokPauseNotice.PAUSED_KEY), sink.keys);

        notice.reset();
        notice.observe(true, true, sink);
        assertEquals(4, sink.keys.size());
        notice.observe(true, true, sink);
        assertEquals(4, sink.keys.size());
    }

    @Test
    @DisplayName("Chat posting stays on the client notice helper, not the remote port")
    void chatStaysOffTheRemotePort() throws Exception {
        String port = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/remote/stability/StabilityGenerationPort.java"));
        String cap = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/generation/ByokHourlyGenerationCap.java"));
        String chat = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/notice/ClientChatNoticeSink.java"));
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        String lang = Files.readString(Path.of(
                "src/main/resources/assets/aimbientmusic/lang/en_us.json"));

        assertFalse(port.contains("displayClientMessage"));
        assertFalse(port.contains("net.minecraft.client"));
        assertFalse(cap.contains("displayClientMessage"));
        assertFalse(cap.contains("net.minecraft.client"));
        assertTrue(chat.contains("@OnlyIn(Dist.CLIENT)"));
        assertTrue(chat.contains("displayClientMessage"));
        assertTrue(events.contains("ByokPauseNotice"));
        assertTrue(events.contains("HostedLimitNotice"));
        assertTrue(events.contains("ClientChatNoticeSink"));
        assertTrue(lang.contains("\"aimbientmusic.notice.byokHourlyCap\""));
        assertTrue(lang.contains("\"aimbientmusic.notice.byokPaused\""));
        assertTrue(lang.contains("\"aimbientmusic.status.byokHourlyCap\""));
        assertTrue(lang.contains("\"aimbientmusic.status.byokPaused\""));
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

    private static final class RecordingSink implements NoticeSink {
        private final List<String> keys = new ArrayList<>();

        @Override
        public void post(String langKey) {
            keys.add(langKey);
        }
    }

    private static final class FakeGeneration implements GenerationPort {
        private final List<String> requestIds = new ArrayList<>();

        @Override
        public GenerationAvailability availability() {
            return GenerationAvailability.AVAILABLE;
        }

        @Override
        public void requestAsync(TrackRequest request, String requestId) {
            requestIds.add(requestId);
        }

        @Override
        public void cancel(String requestId) {
            // Fake port records nothing on cancel.
        }
    }

    private static final class FakeClock extends Clock {
        private long millis;

        void advance(long deltaMillis) {
            millis += deltaMillis;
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
