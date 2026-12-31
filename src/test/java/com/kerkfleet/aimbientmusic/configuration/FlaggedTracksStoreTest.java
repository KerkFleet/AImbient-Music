package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.FlaggedTrackIndex;

/**
 * Persistence, malformed-file, and atomic-write coverage for flagged tracks.
 */
class FlaggedTracksStoreTest {

    private static final Executor SAME_THREAD = Runnable::run;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Missing flagged-tracks.yml means no flags")
    void missingFileMeansNoFlags() {
        FlaggedTrackIndex index = new FlaggedTrackIndex();
        FlaggedTracksStore store = new FlaggedTracksStore(tempDir, index, SAME_THREAD);
        store.load();
        assertTrue(index.isEmpty());
        assertFalse(Files.exists(store.file()));
    }

    @Test
    @DisplayName("Flags persist across reload by id and sha256")
    void flagsPersistAcrossReload() throws IOException {
        FlaggedTrackIndex index = new FlaggedTrackIndex();
        FlaggedTracksStore store = new FlaggedTracksStore(tempDir, index, SAME_THREAD);
        store.load();
        store.flag("track-a", "abc123");
        String saved = Files.readString(store.file());
        assertTrue(saved.contains("id: \"track-a\""), saved);
        assertTrue(saved.contains("sha256: \"abc123\""), saved);

        FlaggedTrackIndex reloaded = new FlaggedTrackIndex();
        FlaggedTracksStore again = new FlaggedTracksStore(tempDir, reloaded, SAME_THREAD);
        again.load();
        assertTrue(reloaded.excludes("track-a", ""));
        assertTrue(reloaded.excludes("other-id", "abc123"));
    }

    @Test
    @DisplayName("Removing an entry restores the track after reload")
    void removingEntryRestoresTrack() throws IOException {
        FlaggedTrackIndex index = new FlaggedTrackIndex();
        FlaggedTracksStore store = new FlaggedTracksStore(tempDir, index, SAME_THREAD);
        store.load();
        store.flag("track-a", "abc123");
        store.flag("track-b", "def456");
        Files.writeString(store.file(), """
                flagged:
                  - id: "track-b"
                    sha256: "def456"
                """);
        store.reload();
        assertFalse(index.excludes("track-a", "abc123"));
        assertTrue(index.excludes("track-b", "def456"));
    }

    @Test
    @DisplayName("Malformed file WARNs once, is treated as empty, and is not overwritten")
    void malformedFileWarnsOnceAndIsNotOverwritten() throws IOException {
        Path file = tempDir.resolve("aimbient-music").resolve("flagged-tracks.yml");
        Files.createDirectories(tempDir.resolve("aimbient-music"));
        Files.writeString(file, "flagged: [unterminated");
        FlaggedTrackIndex index = new FlaggedTrackIndex();
        FlaggedTracksStore store = new FlaggedTracksStore(tempDir, index, SAME_THREAD);
        try (LogCapture logs = LogCapture.attach(FlaggedTracksStore.class)) {
            store.load();
            store.load();
            store.flag("track-a", "abc123");
            assertEquals(1, logs.warnCount());
            assertTrue(logs.joined().contains("malformed"));
        }
        assertTrue(index.excludes("track-a", "abc123"));
        assertTrue(store.malformed());
        assertEquals("flagged: [unterminated", Files.readString(file));
    }

    @Test
    @DisplayName("Atomic write failure leaves the original file intact")
    void atomicWriteFailureLeavesOriginalIntact() throws IOException {
        FlaggedTrackIndex index = new FlaggedTrackIndex();
        FlaggedTracksStore store = new FlaggedTracksStore(tempDir, index, SAME_THREAD);
        store.load();
        store.flag("track-a", "aaa");
        String original = Files.readString(store.file());

        FlaggedTracksStore failing = new FlaggedTracksStore(
                tempDir, index, SAME_THREAD, (temp, destination) -> {
                    throw new IOException("simulated atomic move failure");
                });
        failing.load();
        failing.flag("track-b", "bbb");
        assertEquals(original, Files.readString(store.file()));
        assertTrue(index.excludes("track-b", "bbb"));
    }

    @Test
    @DisplayName("Flagging the same track twice stores one entry")
    void doubleFlagStoresOneEntry() throws IOException {
        FlaggedTrackIndex index = new FlaggedTrackIndex();
        FlaggedTracksStore store = new FlaggedTracksStore(tempDir, index, SAME_THREAD);
        store.load();
        store.flag("track-a", "abc123");
        store.flag("track-a", "abc123");
        assertEquals(1, index.snapshot().size());
        String saved = Files.readString(store.file());
        assertEquals(1, saved.split("id:").length - 1);
    }

    @Test
    @DisplayName("Flag writes run on the supplied disk executor, not the caller")
    void writesRunOffTheCallerThread() throws Exception {
        FlaggedTrackIndex index = new FlaggedTrackIndex();
        ExecutorService disk = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "flag-disk");
            thread.setDaemon(true);
            return thread;
        });
        AtomicReference<String> writer = new AtomicReference<>();
        Executor recording = command -> disk.execute(() -> {
            writer.set(Thread.currentThread().getName());
            command.run();
        });
        try {
            FlaggedTracksStore store = new FlaggedTracksStore(tempDir, index, recording);
            store.load();
            store.flag("track-a", "abc123");
            disk.submit(() -> Boolean.TRUE).get(5, TimeUnit.SECONDS);
            assertEquals("flag-disk", writer.get());
            assertTrue(Files.exists(store.file()));
        } finally {
            disk.shutdownNow();
        }
    }
}
