package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;

/**
 * YAML default for {@code library.max_cache_mb}.
 */
class LibraryConfigDefaultsTest {

    @Test
    @DisplayName("library.max_cache_mb defaults to 500")
    void maxCacheMbDefaultsToFiveHundred() throws Exception {
        assertEquals(500, MusicConfigDefaults.Library.MAX_CACHE_MB.getDefaultValue());
        assertEquals("library.max_cache_mb", MusicConfigDefaults.Library.MAX_CACHE_MB.getPath());
        try (var in = LibraryConfigDefaultsTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            assertTrue(in != null);
            String defaults = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(defaults.contains("max_cache_mb: 500"));
        }
    }
}
