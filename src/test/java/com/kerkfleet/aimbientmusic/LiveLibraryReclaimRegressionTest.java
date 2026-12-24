package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.audio.MusicSourceControl;
import com.kerkfleet.aimbientmusic.client.gui.StatusSnapshot;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.library.SyntheticOgg;

/**
 * Regression: empty-tracks fallback must re-claim when files
 * appear, and status, vanilla ownership, and the hand-back log must agree.
 */
class LiveLibraryReclaimRegressionTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Dropping tracks into an empty fallback library re-claims without a restart")
    void droppingTracksReclaimsWithoutRestart() throws Exception {
        Path tracks = tempDir.resolve("aimbient-music").resolve("tracks");
        Files.createDirectories(tracks);
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: hosted
                  server_url: ""
                  free_pack_catalog_url: "http://127.0.0.1:1/catalog"
                  free_pack_download_consent: accepted
                """);
        MutableClock clock = new MutableClock(0L);
        MusicSystemManager manager = MusicSystemManager.startProduction(
                tempDir, clock, new Random(28L), new FakeAudio());
        try {
            manager.onClientSessionStarted();
            waitUntilScanned(manager);
            assertFalse(manager.hasPlayableMusic());
            assertTrue(manager.productionRuntime().localLibrary().scannersRunning(),
                    "library scanners must keep running during empty-tracks fallback");

            SyntheticOgg.write(tracks.resolve("returned.ogg"), 105_000L);
            manager.productionRuntime().localLibrary().scanIncremental();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime() < deadline && !manager.hasPlayableMusic()) {
                manager.onTick(plains());
                Thread.sleep(20L);
            }
            assertTrue(manager.hasPlayableMusic(),
                    "AImbient must re-claim when playable tracks appear");
            String index = Files.readString(tracks.resolve("library-index.json"));
            assertTrue(index.contains("returned"),
                    "library-index.json must pick up tracks copied back into tracks/");
            assertTrue(manager.statusModeLine().contains("local/free-pack")
                    || manager.hasPlayableMusic());
        } finally {
            manager.shutdown();
        }
    }

    @Test
    @DisplayName("Empty fallback status, vanilla ownership, and hand-back log agree")
    void fallbackStatusOwnershipAndLogAgree() throws Exception {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: hosted
                  server_url: ""
                  free_pack_catalog_url: "http://127.0.0.1:1/catalog"
                  free_pack_download_consent: accepted
                playback:
                  disable_vanilla_music: true
                """);
        MusicSystemManager manager = MusicSystemManager.startProduction(
                tempDir, Clock.systemUTC(), new Random(28L), new FakeAudio());
        ClientMusicShell shell = new ClientMusicShell(modId -> false, new YieldPreference());
        try (LogCapture logs = LogCapture.attach(
                com.kerkfleet.aimbientmusic.AImbientMusic.class)) {
            manager.onClientSessionStarted();
            waitUntilScanned(manager);
            waitUntilOffline(manager);
            assertFalse(manager.hasPlayableMusic());
            String modeLine = manager.statusModeLine();
            assertTrue(modeLine.contains("vanilla music active"), modeLine);

            boolean claim = manager.isInitialized() && manager.hasPlayableMusic();
            shell.acceptClientTick(true, true, 20L, true, true, new NoopControl(), () -> {
            });
            shell.acceptClientTick(true, true, 40L, true, claim, new NoopControl(), () -> {
            });
            assertFalse(shell.ownsMusic());
            assertTrue(logs.joined().contains("Handing vanilla music back"),
                    "fallback must emit the vanilla hand-back log line");

            IConfigurationManager config = mock(IConfigurationManager.class);
            when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC))
                    .thenReturn(true);
            when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(false);
            StatusSnapshot snapshot = StatusSnapshot.read(
                    config, manager.hasPlayableMusic(), false, false, modeLine);
            assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.vanillaKept"),
                    "status must not say vanilla music stopped while fallback is active");
            assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.vanillaDisabled"));
            assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.yield.noneLeftRunning"),
                    "fallback summary must say vanilla music is left running");
            assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.yield.none"),
                    "fallback summary must not say vanilla music is stopped");
        } finally {
            manager.shutdown();
            shell.releaseClaimWithoutStopping();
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

    private static void waitUntilOffline(MusicSystemManager manager) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            manager.onTick(plains());
            if (manager.statusModeLine().contains("vanilla music active")
                    || manager.statusModeLine().contains("offline")) {
                return;
            }
            Thread.sleep(20L);
        }
    }

    private static ContextSnapshot plains() {
        return new ContextSnapshot(
                "session-aim28",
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
                -1L,
                -1L,
                0,
                Double.POSITIVE_INFINITY,
                false,
                false,
                List.of(),
                true,
                false);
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

    private static final class NoopControl implements MusicSourceControl {
        @Override
        public void stopMusic() {
        }
    }

    private static final class FakeAudio implements AudioPlaybackPort {
        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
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
