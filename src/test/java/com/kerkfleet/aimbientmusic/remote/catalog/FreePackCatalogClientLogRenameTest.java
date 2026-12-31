package com.kerkfleet.aimbientmusic.remote.catalog;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Catalog DEBUG and WARN logs use Creator-Funded Catalog.
 */
class FreePackCatalogClientLogRenameTest {

    private static final String OLD_PHRASE = "Free Music Pack catalog request failed";
    private static final String NEW_PHRASE = "Creator-Funded Catalog request failed";
    private static final String OLD_NAME = "Free Music Pack";
    private static final String NEW_NAME = "Creator-Funded Catalog";
    private static final Path CLIENT = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/remote/catalog/FreePackCatalogClient.java");
    private static final Path CACHE = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/remote/catalog/CatalogCacheStore.java");

    private static final String[] OLD_LOG_LINES = {
            "Free Music Pack catalog returned HTTP",
            "Free Music Pack catalog body was not usable",
            "Ignoring unreadable Free Music Pack catalog cache",
            "Could not read Free Music Pack catalog cache",
            "Free Music Pack catalog caching disabled"
    };
    private static final String[] NEW_LOG_LINES = {
            "Creator-Funded Catalog catalog returned HTTP",
            "Creator-Funded Catalog catalog body was not usable",
            "Ignoring unreadable Creator-Funded Catalog catalog cache",
            "Could not read Creator-Funded Catalog catalog cache",
            "Creator-Funded Catalog catalog caching disabled"
    };

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Catalog client source drops the old request-failed phrase and uses Creator-Funded Catalog")
    void catalogClientSourceUsesCreatorFundedCatalogRequestFailed() throws Exception {
        String source = Files.readString(CLIENT);

        assertFalse(source.contains(OLD_PHRASE), source);
        assertTrue(source.contains(NEW_PHRASE), source);
        assertTrue(source.contains("LOGGER.debug(\"" + NEW_PHRASE + "\")"), source);
    }

    @Test
    @DisplayName("Failed catalog request logs Creator-Funded Catalog and not the old phrase")
    void failedCatalogRequestLogsCreatorFundedCatalog() throws Exception {
        CatalogHttpFixture server = CatalogHttpFixture.start();
        String url = server.url("/catalog.json");
        server.close();
        RemoteHttpTransport transport = new RemoteHttpTransport();
        FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
        FreePackCatalogClient client = new FreePackCatalogClient(
                transport, FreePackCatalogClient.cacheFile(tempDir), clock, clock);
        try (LogCapture logs = LogCapture.attach(FreePackCatalogClient.class)) {
            client.refresh(URI.create(url)).orTimeout(10, TimeUnit.SECONDS).join();
            String captured = logs.joined();
            assertFalse(captured.contains(OLD_PHRASE), captured);
            assertTrue(captured.contains(NEW_PHRASE), captured);
        } finally {
            transport.close();
        }
    }

    @Test
    @DisplayName("Remaining catalog log lines use Creator-Funded Catalog and no longer say Free Music Pack")
    void remainingCatalogLogLinesUseCreatorFundedCatalog() throws Exception {
        String clientSource = Files.readString(CLIENT);
        String cacheSource = Files.readString(CACHE);
        for (String oldLine : OLD_LOG_LINES) {
            assertFalse(clientSource.contains(oldLine), clientSource);
            assertFalse(cacheSource.contains(oldLine), cacheSource);
        }
        assertTrue(clientSource.contains("LOGGER.debug(\"" + NEW_LOG_LINES[0] + " {}\""), clientSource);
        assertTrue(clientSource.contains("LOGGER.debug(\"" + NEW_LOG_LINES[1] + "\")"), clientSource);
        assertTrue(cacheSource.contains("LOGGER.debug(\"" + NEW_LOG_LINES[2] + "\")"), cacheSource);
        assertTrue(cacheSource.contains("LOGGER.debug(\"" + NEW_LOG_LINES[3] + ": {}\""), cacheSource);
        assertTrue(cacheSource.contains("LOGGER.warn(\"" + NEW_LOG_LINES[4]
                + "; config directory is not writable\")"), cacheSource);

        String httpLogs = captureHttpStatusAndUnusableBodyLogs();
        assertLoggedNewName(httpLogs, NEW_LOG_LINES[0] + " 503");
        assertLoggedNewName(httpLogs, NEW_LOG_LINES[1]);

        String unreadableLogs = captureUnreadableCacheLogs();
        assertLoggedNewName(unreadableLogs, NEW_LOG_LINES[2]);

        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            String unreadLogs = captureUnreadableFileLogs();
            assertLoggedNewName(unreadLogs, NEW_LOG_LINES[3]);
            String readOnlyLogs = captureReadOnlyCacheLogs();
            assertLoggedNewName(readOnlyLogs, NEW_LOG_LINES[4]);
        }
    }

    private String captureHttpStatusAndUnusableBodyLogs() throws Exception {
        try (CatalogHttpFixture server = CatalogHttpFixture.start();
                LogCapture logs = LogCapture.attach(FreePackCatalogClient.class)) {
            server.json("/status.json", 503, CatalogHttpFixture.utf8("unavailable"), null);
            server.json("/body.json", 200, CatalogHttpFixture.utf8("not-a-catalog"), null);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
            try {
                FreePackCatalogClient statusClient = new FreePackCatalogClient(
                        transport, FreePackCatalogClient.cacheFile(tempDir.resolve("http-status")), clock, clock);
                statusClient.refresh(URI.create(server.url("/status.json")))
                        .orTimeout(10, TimeUnit.SECONDS).join();
                FreePackCatalogClient bodyClient = new FreePackCatalogClient(
                        transport, FreePackCatalogClient.cacheFile(tempDir.resolve("http-body")), clock, clock);
                bodyClient.refresh(URI.create(server.url("/body.json")))
                        .orTimeout(10, TimeUnit.SECONDS).join();
                return logs.joined();
            } finally {
                transport.close();
            }
        }
    }

    private String captureUnreadableCacheLogs() throws Exception {
        Path cacheFile = FreePackCatalogClient.cacheFile(tempDir.resolve("unreadable-json"));
        Files.createDirectories(parentOf(cacheFile));
        Files.writeString(cacheFile, "{}", StandardCharsets.UTF_8);
        RemoteHttpTransport transport = new RemoteHttpTransport();
        FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
        try (LogCapture logs = LogCapture.attach(CatalogCacheStore.class)) {
            new FreePackCatalogClient(transport, cacheFile, clock, clock);
            return logs.joined();
        } finally {
            transport.close();
        }
    }

    private String captureUnreadableFileLogs() throws Exception {
        Path cacheFile = FreePackCatalogClient.cacheFile(tempDir.resolve("unreadable-file"));
        Files.createDirectories(parentOf(cacheFile));
        Files.writeString(cacheFile, "{}", StandardCharsets.UTF_8);
        Set<PosixFilePermission> none = PosixFilePermissions.fromString("---------");
        Files.setPosixFilePermissions(cacheFile, none);
        RemoteHttpTransport transport = new RemoteHttpTransport();
        FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
        try (LogCapture logs = LogCapture.attach(CatalogCacheStore.class)) {
            new FreePackCatalogClient(transport, cacheFile, clock, clock);
            return logs.joined();
        } finally {
            Files.setPosixFilePermissions(cacheFile, PosixFilePermissions.fromString("rw-------"));
            transport.close();
        }
    }

    private String captureReadOnlyCacheLogs() throws Exception {
        Path configDir = tempDir.resolve("readonly-config");
        Files.createDirectories(configDir);
        Set<PosixFilePermission> readOnly = PosixFilePermissions.fromString("r-x------");
        Files.setPosixFilePermissions(configDir, readOnly);
        RemoteHttpTransport transport = new RemoteHttpTransport();
        FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
        try (LogCapture logs = LogCapture.attach(CatalogCacheStore.class)) {
            new FreePackCatalogClient(
                    transport, FreePackCatalogClient.cacheFile(configDir), clock, clock);
            return logs.joined();
        } finally {
            Files.setPosixFilePermissions(configDir, PosixFilePermissions.fromString("rwx------"));
            transport.close();
        }
    }

    private static Path parentOf(Path path) {
        Path parent = path.getParent();
        assertTrue(parent != null);
        return parent;
    }

    private static void assertLoggedNewName(String captured, String newLine) {
        assertFalse(captured.contains(OLD_NAME), captured);
        assertTrue(captured.contains(NEW_NAME), captured);
        assertTrue(captured.contains(newLine), captured);
    }
}
