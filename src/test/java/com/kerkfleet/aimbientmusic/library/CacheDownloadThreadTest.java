package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * AIM-25 regression: cache audio downloads must not start HTTP on the caller.
 */
class CacheDownloadThreadTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Session cache download is dispatched off the caller thread")
    void sessionDownloadDoesNotRunOnCallerThread() throws Exception {
        byte[] audio = SyntheticOgg.bytes(58_200L, 200);
        String sha = CacheTestSupport.sha256Hex(audio);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/pass-0001.ogg", 200, audio);
            CatalogTrackV1 entry = libraryPassEntry(server.url("/pass-0001.ogg"), sha);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            SessionTrackCache cache = new SessionTrackCache(
                    SessionTrackCache.cacheDirectory(tempDir), 200, clock);
            cache.start();
            ThreadCapture capture = ThreadCapture.attach(RemoteHttpTransport.class);
            try {
                String caller = Thread.currentThread().getName();
                CacheTestSupport.join(cache.download(entry, transport));
                assertRemoteGetOffCaller(capture.remoteGetThreads(), caller);
            } finally {
                capture.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Free-pack cache download is dispatched off the caller thread")
    void freePackDownloadDoesNotRunOnCallerThread() throws Exception {
        byte[] audio = SyntheticOgg.bytes(112_400L, 200);
        String sha = CacheTestSupport.sha256Hex(audio);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/free-0001.ogg", 200, audio);
            CatalogTrackV1 entry = freePackEntry(server.url("/free-0001.ogg"), sha);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            FreePackTrackCache cache = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(tempDir), 250, clock);
            cache.start();
            ThreadCapture capture = ThreadCapture.attach(RemoteHttpTransport.class);
            try {
                String caller = Thread.currentThread().getName();
                CacheTestSupport.join(cache.download(entry, transport));
                assertRemoteGetOffCaller(capture.remoteGetThreads(), caller);
            } finally {
                capture.close();
                transport.close();
            }
        }
    }

    private static void assertRemoteGetOffCaller(List<String> threads, String caller) {
        assertFalse(threads.isEmpty(), "expected Remote GET debug lines");
        for (String thread : threads) {
            assertFalse(caller.equals(thread),
                    "audio download must not start on the caller thread, saw " + thread);
            assertTrue(thread.startsWith("aimbient-remote-"),
                    "audio download must run on the remote executor, saw " + thread);
        }
    }

    private static CatalogTrackV1 libraryPassEntry(String url, String sha) throws Exception {
        CatalogV1 catalog = CacheTestSupport.parseFixture(
                "contracts/v1/examples/catalog.library-pass.valid.json");
        return CacheTestSupport.rewrite(catalog.tracks().get(0), url, sha);
    }

    private static CatalogTrackV1 freePackEntry(String url, String sha) throws Exception {
        CatalogV1 catalog = CacheTestSupport.parseFixture(
                "contracts/v1/examples/catalog.free-pack.valid.json");
        return CacheTestSupport.rewrite(catalog.tracks().get(0), url, sha);
    }

    private static final class ThreadCapture extends AbstractAppender implements AutoCloseable {
        private final Logger logger;
        private final Level previous;
        private final List<String> threads = new ArrayList<>();

        private ThreadCapture(Logger logger) {
            super("aimbient-cache-thread-capture", null, null, true, Property.EMPTY_ARRAY);
            this.logger = logger;
            this.previous = logger.getLevel();
            start();
            logger.addAppender(this);
            logger.setLevel(Level.DEBUG);
        }

        static ThreadCapture attach(Class<?> type) {
            return new ThreadCapture((Logger) LogManager.getLogger(type));
        }

        synchronized List<String> remoteGetThreads() {
            return List.copyOf(threads);
        }

        @Override
        public synchronized void append(LogEvent event) {
            String message = event.getMessage().getFormattedMessage();
            if (message.startsWith("Remote GET")) {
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
