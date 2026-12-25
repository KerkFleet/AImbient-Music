package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Bundled YAML and Java defaults must not name the retired API host.
 */
class BundledDefaultsHostTest {

    private static final String LEGACY_HOST = "aimbient-music" + ".com";

    @Test
    @DisplayName("Bundled defaults contain no retired API host")
    void bundledDefaultsContainNoLegacyApiHost() throws Exception {
        try (InputStream input = BundledDefaultsHostTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            assertNotNull(input, "Bundled defaults resource is missing");
            String yaml = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertFalse(yaml.contains(LEGACY_HOST), yaml);
            assertTrue(yaml.contains("https://api.aimbientmusic.com"));
        }

        String javaDefaults = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/configuration/MusicConfigDefaults.java"));
        assertFalse(javaDefaults.contains(LEGACY_HOST), javaDefaults);

        List<String> legacyDefaults = new ArrayList<>();
        collectLegacyStringDefaults(MusicConfigDefaults.class, legacyDefaults);
        assertTrue(legacyDefaults.isEmpty(), String.join(", ", legacyDefaults));
    }

    private static void collectLegacyStringDefaults(Class<?> type, List<String> hits) throws IllegalAccessException {
        for (Field field : type.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !ConfigPath.class.isAssignableFrom(field.getType())) {
                continue;
            }
            field.setAccessible(true);
            Object value = field.get(null);
            if (!(value instanceof ConfigPath<?> path) || !path.hasDefaultValue()) {
                continue;
            }
            Object defaultValue = path.getDefaultValue();
            if (defaultValue instanceof String text && text.contains(LEGACY_HOST)) {
                hits.add(path.getPath() + "=" + text);
            }
        }
        for (Class<?> nested : type.getDeclaredClasses()) {
            collectLegacyStringDefaults(nested, hits);
        }
    }
}
