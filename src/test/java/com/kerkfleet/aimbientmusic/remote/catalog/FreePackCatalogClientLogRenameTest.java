package com.kerkfleet.aimbientmusic.remote.catalog;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Catalog request-failure DEBUG log uses Creator-Funded Catalog.
 */
class FreePackCatalogClientLogRenameTest {

    private static final String OLD_PHRASE = "Free Music Pack catalog request failed";
    private static final String NEW_PHRASE = "Creator-Funded Catalog request failed";
    private static final Path CLIENT = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/remote/catalog/FreePackCatalogClient.java");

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
}
