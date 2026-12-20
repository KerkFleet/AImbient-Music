package com.kerkfleet.aimbientmusic.client.gui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

import com.kerkfleet.aimbientmusic.AImbientMusic;

/**
 * Opens the game config directory. A missing folder is created. Failures are logged.
 */
public final class ConfigFolderOpener {

    public static final String CONFIG_DIRECTORY = "config";

    private ConfigFolderOpener() {
    }

    public static boolean open(Path directory, Consumer<Path> launcher) {
        try {
            Path dir = directory == null ? Path.of(CONFIG_DIRECTORY) : directory;
            Files.createDirectories(dir);
            if (launcher != null) {
                launcher.accept(dir);
            }
            return true;
        } catch (Exception failure) {
            AImbientMusic.LOGGER.warn("Could not open config folder: {}", failure.getMessage());
            return false;
        }
    }
}
