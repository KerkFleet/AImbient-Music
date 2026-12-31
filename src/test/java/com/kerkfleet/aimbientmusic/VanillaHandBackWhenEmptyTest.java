package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.audio.MusicSourceControl;
import com.kerkfleet.aimbientmusic.client.audio.VanillaMusicSuppressionPolicy;
import com.kerkfleet.aimbientmusic.client.events.ClientEvents;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.library.SyntheticWav;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.client.event.sound.PlaySoundEvent;

/**
 * Spec DW-17 regression: empty tracks with a ready system must hand vanilla
 * music back through PlaySoundEvent.
 */
class VanillaHandBackWhenEmptyTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Empty tracks with system ready no longer suppress vanilla music")
    void emptyTracksHandVanillaMusicBack() throws Exception {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: local_only
                """);
        MutableClock clock = new MutableClock(0L);
        FakeAudio audio = new FakeAudio();
        MusicSystemManager manager = MusicSystemManager.startProduction(
                tempDir,
                clock,
                new Random(28L),
                audio);
        ClientMusicShell shell = new ClientMusicShell(modId -> false, new YieldPreference());
        ClientMusicShell.install(shell);
        try {
            manager.onClientSessionStarted();
            waitUntilScanned(manager);
            assertTrue(manager.isInitialized());
            assertFalse(manager.hasPlayableMusic());
            Path freePackCache = tempDir.resolve("aimbient-music").resolve("cache").resolve("free-pack");
            assertTrue(!Files.isDirectory(freePackCache) || isEmptyDirectory(freePackCache));

            boolean claim = manager.isInitialized() && manager.hasPlayableMusic();
            shell.acceptClientTick(true, true, 20L, true, claim, new NoopControl(), () -> {
            });
            assertFalse(shell.ownsMusic());
            assertFalse(VanillaMusicSuppressionPolicy.shouldCancel(
                    "minecraft:music.game", "MUSIC", shell.ownsMusic()));

            PlaySoundEvent event = playEvent();
            ClientEvents.onPlaySound(event);
            verify(event, never()).setSound(null);

            manager.onTick(combatSnapshot(clock.millis()));
            for (int i = 0; i < 14; i++) {
                clock.advance(1_000L);
                manager.onTick(combatSnapshot(clock.millis()));
            }
            assertTrue(audio.plays.isEmpty());

            Path track = tempDir.resolve("aimbient-music").resolve("tracks").resolve("drop.wav");
            SyntheticWav.write(track, 105_000L);
            manager.productionRuntime().localLibrary().scanNow();
            assertTrue(manager.hasPlayableMusic());
            shell.acceptClientTick(true, true, 40L, true, true, new NoopControl(), () -> {
            });
            assertTrue(shell.ownsMusic());
        } finally {
            manager.shutdown();
            shell.releaseClaimWithoutStopping();
        }
    }

    private static boolean isEmptyDirectory(Path directory) throws Exception {
        try (Stream<Path> stream = Files.list(directory)) {
            return stream.findAny().isEmpty();
        }
    }

    private static void waitUntilScanned(MusicSystemManager manager) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (manager.productionRuntime() != null
                    && manager.productionRuntime().localLibrary() != null
                    && manager.productionRuntime().localLibrary().scannersRunning()) {
                manager.productionRuntime().localLibrary().scanNow();
                return;
            }
            Thread.sleep(20L);
        }
        if (manager.productionRuntime() != null && manager.productionRuntime().localLibrary() != null) {
            manager.productionRuntime().localLibrary().scanNow();
        }
    }

    private static ContextSnapshot combatSnapshot(long now) {
        return new ContextSnapshot(
                "session-empty",
                "overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                64,
                15,
                true,
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                20.0f,
                20.0f,
                now,
                -1L,
                1,
                8.0,
                false,
                false,
                List.of(),
                true,
                false,
                "SURFACE",
                "",
                0.8f,
                "",
                false,
                false,
                false,
                0,
                1);
    }

    private static PlaySoundEvent playEvent() {
        SoundInstance sound = mock(SoundInstance.class);
        when(sound.getLocation()).thenReturn(ResourceLocation.fromNamespaceAndPath("minecraft", "music.game"));
        when(sound.getSource()).thenReturn(SoundSource.MUSIC);
        PlaySoundEvent event = mock(PlaySoundEvent.class);
        when(event.getSound()).thenReturn(sound);
        return event;
    }

    private static final class NoopControl implements MusicSourceControl {
        @Override
        public void stopMusic() {
        }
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

    private static final class FakeAudio implements AudioPlaybackPort {
        final List<String> plays = new ArrayList<>();

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            plays.add(track.id());
        }

        @Override
        public void setLooping(boolean loop) {
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
        }

        @Override
        public void setPaused(boolean paused) {
        }

        @Override
        public void setDucked(boolean ducked) {
        }

        @Override
        public void stopAll(FadeReason reason) {
        }

        @Override
        public PlaybackSnapshot snapshot() {
            return new PlaybackSnapshot(false, false, null, 0L);
        }

        @Override
        public void setListener(PlaybackListener listener) {
        }
    }
}
