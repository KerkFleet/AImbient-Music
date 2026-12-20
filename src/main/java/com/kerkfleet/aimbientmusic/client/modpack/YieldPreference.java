package com.kerkfleet.aimbientmusic.client.modpack;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import com.kerkfleet.aimbientmusic.AImbientMusic;

/**
 * Player opt-out for yielding {@code SoundSource.MUSIC}.
 * Stored beside the game config directory, not in the music yaml.
 * Missing or unreadable files mean the player has not opted out.
 */
public final class YieldPreference {

    public static final String FILE_NAME = "aimbient-music-client.properties";
    public static final String OPT_OUT_KEY = "yield_opt_out";

    private volatile boolean optedOut;

    public boolean hasOptedOut() {
        return optedOut;
    }

    public void setOptedOut(boolean optedOut) {
        this.optedOut = optedOut;
    }

    public void load(Path configDirectory) {
        Path file = preferenceFile(configDirectory);
        if (file == null || !Files.isRegularFile(file)) {
            optedOut = false;
            return;
        }
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(file)) {
            properties.load(input);
            optedOut = Boolean.parseBoolean(properties.getProperty(OPT_OUT_KEY, "false"));
        } catch (IOException | RuntimeException failure) {
            optedOut = false;
            AImbientMusic.LOGGER.warn("Could not read yield preference; yielding stays on: {}", failure.getMessage());
        }
    }

    /**
     * @return false when the file could not be written; the in-memory value is kept
     */
    public boolean save(Path configDirectory) {
        Path file = preferenceFile(configDirectory);
        if (file == null) {
            return false;
        }
        Properties properties = new Properties();
        properties.setProperty(OPT_OUT_KEY, Boolean.toString(optedOut));
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (OutputStream output = Files.newOutputStream(file)) {
                properties.store(output, "AImbient Music client preference. Not music-config yaml.");
            }
            return true;
        } catch (IOException failure) {
            AImbientMusic.LOGGER.warn("Could not save yield preference: {}", failure.getMessage());
            return false;
        }
    }

    public static Path preferenceFile(Path configDirectory) {
        if (configDirectory == null) {
            return null;
        }
        return configDirectory.resolve(FILE_NAME);
    }
}
