package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigFolderOpenerTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Opens the config directory and creates it when missing")
    void opensDirectory() {
        Path config = tempDir.resolve("config");
        AtomicReference<Path> opened = new AtomicReference<>();

        boolean result = ConfigFolderOpener.open(config, opened::set);

        assertTrue(result);
        assertTrue(Files.isDirectory(config));
        assertEqualsPath(config, opened.get());
    }

    @Test
    @DisplayName("A failing launcher does not throw")
    void launcherFailure() {
        boolean result = ConfigFolderOpener.open(tempDir, path -> {
            throw new IllegalStateException("desktop unavailable");
        });

        assertFalse(result);
    }

    private static void assertEqualsPath(Path expected, Path actual) {
        org.junit.jupiter.api.Assertions.assertEquals(expected, actual);
    }
}
