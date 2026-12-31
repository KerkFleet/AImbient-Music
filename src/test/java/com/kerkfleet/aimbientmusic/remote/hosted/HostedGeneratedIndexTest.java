package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.library.SyntheticOgg;

/**
 * Origin index coverage: hosted sidecars are recovered, UUID copies are not.
 */
class HostedGeneratedIndexTest {

    private static final String HOSTED_ID = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee";
    private static final String ZIP_ID = "33333333-4444-4555-8666-777777777777";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Hosted sidecar origin is recovered and a UUID zip copy is not")
    void recoversHostedSidecarAndIgnoresUuidCopy() throws Exception {
        Path tracks = tempDir.resolve("aimbient-music").resolve("tracks");
        Files.createDirectories(tracks);
        Files.write(tracks.resolve(HOSTED_ID + ".ogg"), SyntheticOgg.bytes(105_000L, 8));
        Files.writeString(tracks.resolve(HOSTED_ID + ".json"), "{\"origin\":\"hosted\"}");
        Files.write(tracks.resolve(ZIP_ID + ".ogg"), SyntheticOgg.bytes(105_000L, 8));
        Files.writeString(tracks.resolve(ZIP_ID + ".json"), "{\"origin\":\"catalog\"}");

        HostedGeneratedIndex index = new HostedGeneratedIndex(tempDir, tracks);
        index.load();
        assertTrue(index.contains(HOSTED_ID));
        assertFalse(index.contains(ZIP_ID));
        assertFalse(index.contains("forest-day"));
    }

    @Test
    @DisplayName("Recording a generate-response UUID persists across reload")
    void recordPersistsAcrossReload() {
        Path tracks = tempDir.resolve("aimbient-music").resolve("tracks");
        HostedGeneratedIndex index = new HostedGeneratedIndex(tempDir, tracks);
        index.load();
        index.record(HOSTED_ID);
        index.record("gen-abc123");
        assertTrue(index.contains(HOSTED_ID));
        assertFalse(index.contains("gen-abc123"));

        HostedGeneratedIndex reloaded = new HostedGeneratedIndex(tempDir, tracks);
        reloaded.load();
        assertTrue(reloaded.contains(HOSTED_ID));
    }
}
