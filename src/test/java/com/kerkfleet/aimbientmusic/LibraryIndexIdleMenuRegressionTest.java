package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.library.SyntheticWav;

/**
 * Idle-menu ticks must not keep rewriting {@code library-index.json}.
 * Production session end persists play counts once, and rejoin reloads the index.
 */
class LibraryIndexIdleMenuRegressionTest {

    private static final Pattern PLAY_COUNT = Pattern.compile("\"playCount\"\\s*:\\s*(\\d+)");

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Repeated idle-menu session ends write the production index at most once")
    void repeatedIdleSessionEndWritesIndexAtMostOnce() throws Exception {
        Path tracks = prepareLocalOnlyLibrary("idle-track");
        MusicSystemManager manager = startLocalOnly();
        try {
            manager.onClientSessionStarted();
            waitForIndexedTrack(manager, "idle-track");
            LocalTrackLibrary local = manager.productionRuntime().localLibrary();

            manager.onClientSessionEnded();
            int writesAfterFirstEnd = local.indexWriteCount();

            for (int i = 0; i < 25; i++) {
                manager.onClientSessionEnded();
            }

            assertTrue(local.indexWriteCount() - writesAfterFirstEnd <= 1,
                    "idle-menu session ends must not keep rewriting library-index.json");
            assertFalse(local.scannersRunning());

            String edited = Files.readString(tracks.resolve("library-index.json"), StandardCharsets.UTF_8)
                    .replace("\"activity\": \"\"", "\"activity\": \"exploring\"");
            Files.writeString(tracks.resolve("library-index.json"), edited, StandardCharsets.UTF_8);
            for (int i = 0; i < 25; i++) {
                manager.onClientSessionEnded();
            }
            assertEquals(edited, Files.readString(tracks.resolve("library-index.json"), StandardCharsets.UTF_8),
                    "idle-menu ticks must not overwrite a menu edit of library-index.json");

            manager.onClientSessionStarted();
            waitForIndexedTrack(manager, "idle-track");
            LocalTrackLibrary rejoined = manager.productionRuntime().localLibrary();
            assertTrue(rejoined.scannersRunning(), "rejoin must restart library scanners");
            assertEquals("exploring", rejoined.findTrack("idle-track").orElseThrow().tags().activity());
        } finally {
            manager.shutdown();
        }
    }

    @Test
    @DisplayName("recordPlayed persists the play count exactly once when the session ends")
    void recordPlayedPersistsOnceOnSessionEnd() throws Exception {
        Path tracks = prepareLocalOnlyLibrary("played-track");
        MusicSystemManager manager = startLocalOnly();
        try {
            manager.onClientSessionStarted();
            waitForIndexedTrack(manager, "played-track");
            LocalTrackLibrary local = manager.productionRuntime().localLibrary();
            local.recordPlayed("played-track");
            int writesBeforeEnd = local.indexWriteCount();

            manager.onClientSessionEnded();
            for (int i = 0; i < 25; i++) {
                manager.onClientSessionEnded();
            }

            assertEquals(1, playCount(tracks));
            assertTrue(local.indexWriteCount() - writesBeforeEnd <= 1,
                    "play counts must persist in a single session-end write");
        } finally {
            manager.shutdown();
        }
    }

    @Test
    @DisplayName("Shutdown from inside a world still persists play counts once")
    void shutdownFromWorldPersistsPlayCountOnce() throws Exception {
        Path tracks = prepareLocalOnlyLibrary("shutdown-track");
        MusicSystemManager manager = startLocalOnly();
        manager.onClientSessionStarted();
        waitForIndexedTrack(manager, "shutdown-track");
        LocalTrackLibrary local = manager.productionRuntime().localLibrary();
        local.recordPlayed("shutdown-track");
        int writesBeforeShutdown = local.indexWriteCount();

        manager.shutdown();

        assertEquals(1, playCount(tracks));
        assertTrue(local.indexWriteCount() - writesBeforeShutdown <= 1,
                "shutdown from a world must persist the index once");
        assertTrue(local.isClosed());
    }

    private Path prepareLocalOnlyLibrary(String trackId) throws Exception {
        Path tracks = tempDir.resolve("aimbient-music").resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticWav.write(tracks.resolve(trackId + ".wav"), 105_000L);
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: local_only
                """);
        return tracks;
    }

    private MusicSystemManager startLocalOnly() {
        return MusicSystemManager.startProduction(
                tempDir,
                Clock.fixed(Instant.parse("2026-12-24T00:00:00Z"), ZoneOffset.UTC),
                new Random(88L),
                new SilentAudio());
    }

    private static void waitForIndexedTrack(MusicSystemManager manager, String trackId) throws Exception {
        LocalTrackLibrary local = manager.productionRuntime().localLibrary();
        local.start().get(5L, TimeUnit.SECONDS);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (local.findTrack(trackId).isPresent()) {
                return;
            }
            Thread.sleep(20L);
        }
        local.scanNow();
        assertTrue(local.findTrack(trackId).isPresent(), "library must index " + trackId);
    }

    private static int playCount(Path tracks) throws Exception {
        String index = Files.readString(tracks.resolve("library-index.json"), StandardCharsets.UTF_8);
        Matcher matcher = PLAY_COUNT.matcher(index);
        assertTrue(matcher.find(), index);
        return Integer.parseInt(matcher.group(1));
    }

    private static final class SilentAudio implements AudioPlaybackPort {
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
