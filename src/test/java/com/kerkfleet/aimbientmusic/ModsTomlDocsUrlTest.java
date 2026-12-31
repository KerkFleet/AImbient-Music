package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
        List<Path> jars = findMainJars(Path.of("build/libs"));
        assertFalse(jars.isEmpty(), "Expected a main aimbientmusic jar in build/libs");
        for (Path jar : jars) {
            assertMainJarUsesDocsDisplayUrl(jar);
        }
    }

    @Test
    @DisplayName("Built jar check still reads mods.toml when another versioned jar is present")
    void builtJarCheckIgnoresExtraVersionedJars(@TempDir Path libs) throws Exception {
        Path current = writeMainJar(libs, "aimbientmusic-1.0.0.jar", DISPLAY_URL);
        Path simulated = writeMainJar(libs, "aimbientmusic-1.2.3.jar", DISPLAY_URL);
        writeMainJar(libs, "aimbientmusic-1.0.0-slim.jar", OLD_GITHUB_URL);
        writeMainJar(libs, "aimbientmusic-1.2.3-slim.jar", OLD_GITHUB_URL);

        List<Path> jars = findMainJars(libs);
        assertEquals(2, jars.size(), "slim jars must be ignored and extra versions kept");
        assertTrue(jars.contains(current));
        assertTrue(jars.contains(simulated));
        for (Path jar : jars) {
            assertMainJarUsesDocsDisplayUrl(jar);
        }
    }

    private static void assertMainJarUsesDocsDisplayUrl(Path jar) throws IOException {
        String toml = readJarEntry(jar, "META-INF/mods.toml");
        assertTrue(toml.contains(DISPLAY_URL),
                jar + " META-INF/mods.toml must contain " + DISPLAY_URL);
        assertFalse(toml.contains(OLD_GITHUB_URL), toml);
    }

    static List<Path> findMainJars(Path libs) throws IOException {
        List<Path> jars = new ArrayList<>();
        if (!Files.isDirectory(libs)) {
            return jars;
        }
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
        jars.sort(Path::compareTo);
        return jars;
    }

    private static Path writeMainJar(Path libs, String fileName, String displayUrl) throws IOException {
        Path jar = libs.resolve(fileName);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            zip.write((displayUrl + "\n").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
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
