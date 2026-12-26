package com.kerkfleet.aimbientmusic.client.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.client.trigger.ClientContextAdapter;
import com.kerkfleet.aimbientmusic.client.trigger.ClientContextSource;
import com.kerkfleet.aimbientmusic.client.trigger.RawClientObservation;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.core.trigger.StructureSighting;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Wired client path: 1 Hz gate stays, adapter capture feeds director.onTick.
 */
class ClientEventsDirectorWiringTest {

    @Test
    @DisplayName("ClientEvents keeps the 1 Hz gate and calls the adapter before the director")
    void clientEventsKeepsOneHzGateAndAdapter() throws Exception {
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        String shell = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/shell/ClientMusicShell.java"));

        assertTrue(shell.contains("CLIENT_TICKS_PER_SECOND"));
        assertTrue(shell.contains("clientTicks % CLIENT_TICKS_PER_SECOND == 0"));
        assertFalse(shell.contains("gameTime % 20L"));
        assertTrue(events.contains("ClientContextAdapter"));
        assertTrue(events.contains("adapter.capture()"));
        assertTrue(events.contains("systemManager.onTick"));
        assertTrue(events.contains("MinecraftClientContextSource"));
        assertTrue(events.contains("systemManager.clock()"));
        assertTrue(events.contains("EntityPlaceEvent"));
        assertTrue(events.contains("LeftClickBlock"));
        assertTrue(events.contains("ACTIVITY_DETECTOR.reset()"));
        assertFalse(events.contains("onGameTick"));
        assertFalse(events.contains(".getTarget("));
        assertFalse(events.contains("getAllStarts("));
    }

    @Test
    @DisplayName("ClientEvents adapter uses the manager clock")
    void clientEventsSharesManagerClockWithAdapter() throws Exception {
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        int adapterAt = events.indexOf("new ClientContextAdapter(");
        int clockAt = events.indexOf("systemManager.clock()", adapterAt);
        assertTrue(adapterAt >= 0);
        assertTrue(clockAt > adapterAt);
        assertTrue(events.substring(adapterAt, clockAt + "systemManager.clock()".length())
                .contains("systemManager.clock()"));
    }

    @Test
    @DisplayName("Adapter capture feeds the wired director and session end resets it")
    void adapterCaptureFeedsDirector() {
        MutableClock clock = new MutableClock(0L);
        FakeSource source = new FakeSource();
        source.observation = observation(true);
        ClientContextAdapter adapter = new ClientContextAdapter(source, clock);
        FakeLibrary library = new FakeLibrary();
        FakeAudio audio = new FakeAudio();
        MusicSystemManager manager = new MusicSystemManager(
                null, clock, new Random(4L), library, audio, new NoGeneration());

        ClientEvents.applyDirectorTick(manager, adapter);
        assertEquals(MusicDirectorState.IDLE, manager.getDirector().state());
        assertEquals(adapter.sessionId(), manager.getDirector().settled().sessionId());

        source.observation = RawClientObservation.unavailable();
        ClientEvents.applyDirectorTick(manager, adapter);
        assertEquals(MusicDirectorState.IDLE, manager.getDirector().state());
        assertEquals(null, manager.getDirector().settled());
        assertTrue(audio.stopped);
    }

    private static RawClientObservation observation(boolean present) {
        return new RawClientObservation(
                present,
                "minecraft:overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                64,
                15,
                true,
                false,
                6000L,
                false,
                false,
                0.8f,
                "exploring",
                false,
                false,
                20.0f,
                -1L,
                -1L,
                0,
                Double.POSITIVE_INFINITY,
                false,
                false,
                List.of(new StructureSighting("minecraft:village_plains", 1, 2)),
                true,
                false);
    }

    private static final class FakeSource implements ClientContextSource {
        RawClientObservation observation = RawClientObservation.unavailable();

        @Override
        public boolean playerAndLevelPresent() {
            return observation != null && observation.playerAndLevelPresent();
        }

        @Override
        public RawClientObservation read() {
            return observation;
        }
    }

    private static final class MutableClock extends Clock {
        private long millis;

        MutableClock(long startMillis) {
            this.millis = startMillis;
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

    private static final class FakeLibrary implements TrackLibraryPort {
        @Override
        public Optional<LibraryTrack> select(TrackRequest request) {
            return Optional.of(new LibraryTrack(
                    "track-1",
                    Path.of("fake", "track-1.ogg"),
                    105_000L,
                    TrackLengthBucket.MEDIUM,
                    null,
                    false,
                    true));
        }

        @Override
        public void recordPlayed(String trackId) {
            // Fake library does not persist plays.
        }

        @Override
        public void markUnplayable(String trackId) {
            // Fake library keeps tracks playable.
        }
    }

    private static final class FakeAudio implements AudioPlaybackPort {
        boolean stopped;
        PlaybackListener listener;

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            if (listener != null) {
                listener.onPlaybackStarted(track.id());
            }
        }

        @Override
        public void setLooping(boolean loop) {
            // Unused in this wiring check.
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            stopped = true;
        }

        @Override
        public void setPaused(boolean paused) {
            // Unused in this wiring check.
        }

        @Override
        public void setDucked(boolean ducked) {
            // Unused in this wiring check.
        }

        @Override
        public void stopAll(FadeReason reason) {
            stopped = reason == FadeReason.SESSION_END || stopped;
        }

        @Override
        public PlaybackSnapshot snapshot() {
            return new PlaybackSnapshot(false, false, null, 0L);
        }

        @Override
        public void setListener(PlaybackListener listener) {
            this.listener = listener;
        }
    }
}
