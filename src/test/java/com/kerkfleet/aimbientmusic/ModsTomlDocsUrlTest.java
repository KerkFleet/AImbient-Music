package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Forge Mods list docs URL. Source, processed resources, and the built jar
 * all declare the same displayURL.
 */
class ModsTomlDocsUrlTest {

    private static final String DISPLAY_URL = "displayURL=\"https://aimbientmusic.com/docs\"";
    private static final String OLD_GITHUB_URL =
            "displayURL=\"https://github.com/KerkFleet/AImbient-Music\"";

    @Test
    @DisplayName("Source mods.toml sets displayURL to the docs page")
    void sourceModsTomlUsesDocsDisplayUrl() throws Exception {
        String toml = Files.readString(Path.of("src/main/resources/META-INF/mods.toml"));
        assertTrue(toml.contains(DISPLAY_URL), toml);
        assertFalse(toml.contains(OLD_GITHUB_URL), toml);
    }

    @Test
    @DisplayName("Processed mods.toml sets displayURL to the docs page")
    void processedModsTomlUsesDocsDisplayUrl() throws Exception {
        Path processed = Path.of("build/resources/main/META-INF/mods.toml");
        assertTrue(Files.isRegularFile(processed),
                "Expected processed META-INF/mods.toml at " + processed);
        String toml = Files.readString(processed);
        assertTrue(toml.contains(DISPLAY_URL),
                "Processed mods.toml must contain " + DISPLAY_URL);
        assertFalse(toml.contains(OLD_GITHUB_URL), toml);
    }

    @Test
    @DisplayName("Built jar META-INF/mods.toml contains the docs displayURL")
    void builtJarModsTomlUsesDocsDisplayUrl() throws Exception {
        Path jar = findMainJar();
        assertTrue(jar != null, "Expected a main aimbientmusic jar in build/libs");
        String toml = readJarEntry(jar, "META-INF/mods.toml");
        assertTrue(toml.contains(DISPLAY_URL),
                jar + " META-INF/mods.toml must contain " + DISPLAY_URL);
        assertFalse(toml.contains(OLD_GITHUB_URL), toml);
    }

    private static Path findMainJar() throws IOException {
        Path libs = Path.of("build/libs");
        if (!Files.isDirectory(libs)) {
            return null;
        }
        List<Path> jars = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(libs, "aimbientmusic-*.jar")) {
            for (Path candidate : stream) {
                Path fileName = candidate.getFileName();
                if (fileName == null) {
                    continue;
                }
                String name = fileName.toString();
                if (!name.endsWith("-slim.jar")) {
                    jars.add(candidate);
                }
            }
        }
        if (jars.isEmpty()) {
            return null;
        }
        if (jars.size() != 1) {
            throw new IOException("Expected exactly one main mod jar in build/libs, found " + jars);
        }
        return jars.get(0);
    }

    private static String readJarEntry(Path jar, String entryName) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(entryName);
            assertTrue(entry != null, jar + " is missing " + entryName);
            try (InputStream in = zip.getInputStream(entry)) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
    }
}
