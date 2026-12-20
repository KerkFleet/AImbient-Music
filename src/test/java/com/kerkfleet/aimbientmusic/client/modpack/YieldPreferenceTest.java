package com.kerkfleet.aimbientmusic.client.modpack;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class YieldPreferenceTest {

    @TempDir
    Path configDirectory;

    @Test
    @DisplayName("Missing file means the player has not opted out")
    void missingFileDefaultsToYielding() {
        YieldPreference preference = new YieldPreference();
        preference.load(configDirectory);
        assertFalse(preference.hasOptedOut());
    }

    @Test
    @DisplayName("Opt-out round-trips through the client properties file")
    void saveAndLoadOptOut() {
        YieldPreference saved = new YieldPreference();
        saved.setOptedOut(true);
        assertTrue(saved.save(configDirectory));

        YieldPreference loaded = new YieldPreference();
        loaded.load(configDirectory);
        assertTrue(loaded.hasOptedOut());
        assertTrue(Files.exists(configDirectory.resolve(YieldPreference.FILE_NAME)));
    }

    @Test
    @DisplayName("A corrupt file does not crash and does not opt out")
    void corruptFileStaysYielding() throws Exception {
        Files.writeString(configDirectory.resolve(YieldPreference.FILE_NAME), "\u0000\u0001 not properties");
        YieldPreference preference = new YieldPreference();
        preference.load(configDirectory);
        assertFalse(preference.hasOptedOut());
    }

    @Test
    @DisplayName("A null directory does not crash")
    void nullDirectory() {
        YieldPreference preference = new YieldPreference();
        preference.setOptedOut(true);
        preference.load(null);
        assertFalse(preference.hasOptedOut());
        assertFalse(preference.save(null));
    }
}
