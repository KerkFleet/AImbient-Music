package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.MinecraftGameStateGatherer;
import com.kerkfleet.aimbientmusic.client.trigger.ClientContextAdapter;
import com.kerkfleet.aimbientmusic.client.trigger.MinecraftClientContextSource;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.ContextStabilizer;
import com.kerkfleet.aimbientmusic.core.trigger.DirectorSettings;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirector;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Live 1 Hz path: gatherer-equivalent zombie scan, client source, adapter,
 * and director. Hurt timestamps stay unset.
 */
class LiveClientCombatPathRegressionTest {

    private static final long SEED = 23L;

    @Test
    @DisplayName("Gatherer reports zombie count and nearest distance on the live client path")
    void gathererReportsZombieCountAndNearestDistance() throws Exception {
        String gatherer = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/MinecraftGameStateGatherer.java"));
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/trigger/MinecraftClientContextSource.java"));
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        String shell = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/shell/ClientMusicShell.java"));

        assertTrue(gatherer.contains("mob instanceof Enemy"));
        assertTrue(gatherer.contains("getNearbyHostileMobCount")
                || gatherer.contains("nearbyHostileMobCount"));
        assertTrue(gatherer.contains("distanceToNearestHostile"));
        assertTrue(gatherer.contains("ClientHostileLos.hasLineOfSight"));
        assertTrue(gatherer.contains("visibleHostileCountWithin12"));
        assertTrue(gatherer.contains("entitiesForRendering"));
        assertTrue(gatherer.contains("ClientNearbyMobScan.needsRenderingFallback"));
        assertTrue(source.contains("state.getNearbyHostileMobCount()"));
        assertTrue(source.contains("state.getDistanceToNearestHostile()"));
        assertTrue(source.contains("state.getVisibleHostileCountWithin12()"));
        assertTrue(source.contains("state.getCountingAggroMobCount()"));
        assertTrue(events.contains("adapter.capture()"));
        assertTrue(events.contains("systemManager.onTick"));
        assertTrue(shell.contains("clientTicks % CLIENT_TICKS_PER_SECOND == 0"));
        assertFalse(gatherer.contains(".getTarget("));
    }

    @Test
    @DisplayName("Two counting aggro zombies enter combat through the 1 Hz source and adapter")
    void twoScannedZombiesEnterCombatThroughLiveSource() {
        HostileProximity.Result scan = HostileProximity.measure(List.of(
                new HostileProximity.Sample(true, 6.0, true),
                new HostileProximity.Sample(true, 9.0, true)));
        assertEquals(2, scan.count());
        assertEquals(2, scan.visibleCountWithin12());
        assertEquals(6.0, ClientNearbyMobScan.reportedNearest(scan));

        MutableClock clock = new MutableClock(0L);
        IGameState exploring = survivalState(20.0f, -1L, 0, -1.0, 0, 0);
        IGameState fighting = survivalState(
                20.0f,
                -1L,
                scan.count(),
                ClientNearbyMobScan.reportedNearest(scan),
                scan.visibleCountWithin12(),
                2);
        MinecraftGameStateGatherer gatherer = mock(MinecraftGameStateGatherer.class);
        when(gatherer.isStateAvailable()).thenReturn(true);
        when(gatherer.gatherState()).thenReturn(exploring);
        when(gatherer.getLastStructureSightings()).thenReturn(List.of());
        MinecraftClientContextSource source = new MinecraftClientContextSource(
                gatherer, mock(IConfigurationManager.class));
        ClientContextAdapter adapter = new ClientContextAdapter(source, clock);
        ContextStabilizer stabilizer = new ContextStabilizer(clock, new Random(SEED));

        stabilizer.tick(adapter.capture().orElseThrow());
        when(gatherer.gatherState()).thenReturn(fighting);

        ContextSnapshot firstHostile = adapter.capture().orElseThrow();
        assertEquals(2, firstHostile.nearbyHostileCount());
        assertEquals(6.0, firstHostile.nearestHostileDistance());
        assertEquals(2, firstHostile.visibleHostileCountWithin12());
        assertEquals(2, firstHostile.countingAggroMobCount());
        assertEquals(-1L, firstHostile.lastDamageTakenMillis());
        stabilizer.tick(firstHostile);
        assertTrue(stabilizer.inCombat());
    }

    @Test
    @DisplayName("Hostiles behind a wall do not enter combat on the live source path")
    void hostilesBehindWallDoNotEnterCombatThroughLiveSource() {
        HostileProximity.Result scan = HostileProximity.measure(List.of(
                new HostileProximity.Sample(true, 10.0, false),
                new HostileProximity.Sample(true, 14.0, false)));
        assertEquals(2, scan.count());
        assertEquals(0, scan.visibleCountWithin12());

        MutableClock clock = new MutableClock(0L);
        IGameState exploring = survivalState(20.0f, -1L, 0, -1.0, 0, 0);
        IGameState hidden = survivalState(
                20.0f,
                -1L,
                scan.count(),
                ClientNearbyMobScan.reportedNearest(scan),
                scan.visibleCountWithin12(),
                0);
        MinecraftGameStateGatherer gatherer = mock(MinecraftGameStateGatherer.class);
        when(gatherer.isStateAvailable()).thenReturn(true);
        when(gatherer.gatherState()).thenReturn(exploring);
        when(gatherer.getLastStructureSightings()).thenReturn(List.of());
        ClientContextAdapter adapter = new ClientContextAdapter(
                new MinecraftClientContextSource(gatherer, mock(IConfigurationManager.class)),
                clock);
        ContextStabilizer stabilizer = new ContextStabilizer(clock, new Random(SEED));
        stabilizer.tick(adapter.capture().orElseThrow());

        when(gatherer.gatherState()).thenReturn(hidden);
        hold(stabilizer, clock, adapter, 7_000L);

        assertFalse(stabilizer.inCombat());
        assertEquals(0, adapter.capture().orElseThrow().visibleHostileCountWithin12());
        assertTrue(adapter.capture().orElseThrow().hostileWithin(16.0));
    }

    @Test
    @DisplayName("Zero gatherer hostiles keep combat off even after a health drop")
    void zeroGathererHostilesDoNotStartCombatFromHealthDrop() {
        MutableClock clock = new MutableClock(0L);
        IGameState quiet = survivalState(20.0f, -1L, 0, -1.0, 0, 0);
        MinecraftGameStateGatherer gatherer = mock(MinecraftGameStateGatherer.class);
        when(gatherer.isStateAvailable()).thenReturn(true);
        when(gatherer.gatherState()).thenReturn(quiet);
        when(gatherer.getLastStructureSightings()).thenReturn(List.of());
        ClientContextAdapter adapter = new ClientContextAdapter(
                new MinecraftClientContextSource(gatherer, mock(IConfigurationManager.class)),
                clock);
        ContextStabilizer stabilizer = new ContextStabilizer(clock, new Random(SEED));
        stabilizer.tick(adapter.capture().orElseThrow());

        IGameState hurt = survivalState(17.0f, 0L, 0, -1.0, 0, 0);
        when(gatherer.gatherState()).thenReturn(hurt);
        hold(stabilizer, clock, adapter, 5_000L);

        assertFalse(stabilizer.inCombat());
        assertFalse(adapter.capture().orElseThrow().hostileWithin(16.0));
    }

    @Test
    @DisplayName("Live source path crossfades ambient when counting aggro zombies appear")
    void liveSourcePathCrossfadesAfterHostileHold() {
        MutableClock clock = new MutableClock(0L);
        FakeLibrary library = new FakeLibrary();
        FakeAudio audio = new FakeAudio();
        MusicDirector director = new MusicDirector(
                clock,
                new Random(SEED),
                library,
                audio,
                new NoGeneration(),
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS));

        IGameState exploring = survivalState(20.0f, -1L, 0, -1.0, 0, 0);
        MinecraftGameStateGatherer gatherer = mock(MinecraftGameStateGatherer.class);
        when(gatherer.isStateAvailable()).thenReturn(true);
        when(gatherer.gatherState()).thenReturn(exploring);
        when(gatherer.getLastStructureSightings()).thenReturn(List.of());
        when(gatherer.getLastStructureSightings()).thenReturn(List.of());
        ClientContextAdapter adapter = new ClientContextAdapter(
                new MinecraftClientContextSource(gatherer, mock(IConfigurationManager.class)),
                clock);

        director.onTick(adapter.capture().orElseThrow());
        holdDirector(director, clock, adapter, 12_000L);
        holdDirector(director, clock, adapter, 2_000L);
        assertEquals(MusicDirectorState.PLAYING, director.state());
        String ambient = audio.currentTrackId;
        int plays = audio.plays.size();

        HostileProximity.Result scan = HostileProximity.measure(List.of(
                new HostileProximity.Sample(true, 6.0, true),
                new HostileProximity.Sample(true, 8.0, true),
                new HostileProximity.Sample(true, 9.0, true)));
        IGameState fighting = survivalState(
                20.0f,
                -1L,
                scan.count(),
                ClientNearbyMobScan.reportedNearest(scan),
                scan.visibleCountWithin12(),
                3);
        when(gatherer.gatherState()).thenReturn(fighting);
        director.onTick(adapter.capture().orElseThrow());

        assertEquals(MusicDirectorState.PLAYING, director.state());
        assertTrue(audio.plays.size() > plays);
        assertNotEquals(ambient, audio.currentTrackId);
        assertEquals(TransitionMode.CROSSFADE, audio.lastOptions().transition());
        assertTrue(director.looping());
    }

    private static void hold(
            ContextStabilizer stabilizer,
            MutableClock clock,
            ClientContextAdapter adapter,
            long durationMillis) {
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            clock.advance(step);
            stabilizer.tick(adapter.capture().orElseThrow());
            remaining -= step;
        }
    }

    private static void holdDirector(
            MusicDirector director,
            MutableClock clock,
            ClientContextAdapter adapter,
            long durationMillis) {
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            clock.advance(step);
            director.onTick(adapter.capture().orElseThrow());
            remaining -= step;
        }
    }

    private static IGameState survivalState(
            float health,
            long timeSinceLastDamage,
            int hostiles,
            double nearest,
            int visibleWithin12,
            int countingAggro) {
        IGameState state = mock(IGameState.class);
        when(state.isValid()).thenReturn(true);
        when(state.getDimensionId()).thenReturn("minecraft:overworld");
        when(state.getBiomeId()).thenReturn("minecraft:plains");
        when(state.getBiomeTags()).thenReturn(Set.of("minecraft:is_overworld"));
        when(state.getYLevel()).thenReturn(64);
        when(state.getSeaLevel()).thenReturn(63);
        when(state.getSkyLight()).thenReturn(4);
        when(state.getLightLevel()).thenReturn(4);
        when(state.canSeeSky()).thenReturn(true);
        when(state.hasCeiling()).thenReturn(false);
        when(state.getGameTime()).thenReturn(18000L);
        when(state.isRaining()).thenReturn(false);
        when(state.isThundering()).thenReturn(false);
        when(state.getBiomeTemperature()).thenReturn(0.8f);
        when(state.isElytraFlying()).thenReturn(false);
        when(state.isFlying()).thenReturn(false);
        when(state.isSailing()).thenReturn(false);
        when(state.isRiding()).thenReturn(false);
        when(state.isSwimming()).thenReturn(false);
        when(state.isFishing()).thenReturn(false);
        when(state.isSleeping()).thenReturn(false);
        when(state.isSprinting()).thenReturn(false);
        when(state.getMovementSpeed()).thenReturn(0.1);
        when(state.getHealth()).thenReturn(health);
        when(state.getMaxHealth()).thenReturn(20.0f);
        when(state.getTimeSinceLastDamage()).thenReturn(timeSinceLastDamage);
        when(state.getTimeSinceLastAttack()).thenReturn(-1L);
        when(state.getTimeSinceLastCombatDamage()).thenReturn(-1L);
        when(state.getNearbyHostileMobCount()).thenReturn(hostiles);
        when(state.getDistanceToNearestHostile()).thenReturn(nearest);
        when(state.getVisibleHostileCountWithin12()).thenReturn(visibleWithin12);
        when(state.getCountingAggroMobCount()).thenReturn(countingAggro);
        when(state.isBossBarVisible()).thenReturn(false);
        when(state.getNearbyBossEntities()).thenReturn(List.of());
        when(state.isStructureDataAvailable()).thenReturn(true);
        when(state.isPaused()).thenReturn(false);
        when(state.getMainHandItem()).thenReturn(null);
        when(state.isEyesInWater()).thenReturn(false);
        when(state.getBiomePrecipitation()).thenReturn("none");
        return state;
    }

    private static final class MutableClock extends Clock {
        private long millis;

        MutableClock(long startMillis) {
            this.millis = startMillis;
        }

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

    private static final class FakeLibrary implements TrackLibraryPort {
        private int nextId = 1;

        @Override
        public Optional<LibraryTrack> select(TrackRequest request) {
            String id = "track-" + nextId++;
            return Optional.of(new LibraryTrack(
                    id, Path.of("fake", id + ".ogg"), 52_000L, TrackLengthBucket.SHORT, null, false, true));
        }

        @Override
        public void recordPlayed(String trackId) {
        }

        @Override
        public void markUnplayable(String trackId) {
        }
    }

    private static final class FakeAudio implements AudioPlaybackPort {
        final List<PlaybackOptions> plays = new ArrayList<>();
        PlaybackListener listener;
        String currentTrackId;

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            plays.add(options);
            currentTrackId = track.id();
            if (listener != null) {
                listener.onPlaybackStarted(track.id());
            }
        }

        @Override
        public void setLooping(boolean loop) {
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            currentTrackId = null;
        }

        @Override
        public void setPaused(boolean paused) {
        }

        @Override
        public void setDucked(boolean ducked) {
        }

        @Override
        public void stopAll(FadeReason reason) {
            currentTrackId = null;
        }

        @Override
        public PlaybackSnapshot snapshot() {
            return new PlaybackSnapshot(currentTrackId != null, false, currentTrackId, 0L);
        }

        @Override
        public void setListener(PlaybackListener listener) {
            this.listener = listener;
        }

        PlaybackOptions lastOptions() {
            return plays.get(plays.size() - 1);
        }
    }
}
