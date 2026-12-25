package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Named license files declare All Rights Reserved and keep no MIT license declaration.
 */
class ModLicenseMetadataTest {

    private static final Pattern MIT_LICENSE_DECLARATION = Pattern.compile(
            "(?i)(?:\\bMIT\\s+License\\b|License:\\s*MIT\\b|mod_license\\s*=\\s*MIT\\b"
                    + "|licensed under the MIT\\b|\\bMIT\\b)");

    private static final List<Path> NAMED_LICENSE_FILES = List.of(
            Path.of("LICENSE.txt"),
            Path.of("gradle.properties"),
            Path.of("README.md"),
            Path.of("src/main/resources/META-INF/mods.toml"));

    @Test
    @DisplayName("Named license files keep no MIT license declaration")
    void namedLicenseFilesHaveNoMitLicenseDeclaration() throws Exception {
        for (Path file : NAMED_LICENSE_FILES) {
            String text = Files.readString(file);
            assertFalse(containsMitLicenseDeclaration(text),
                    file + " still contains an MIT license declaration");
        }
    }

    @Test
    @DisplayName("Unrelated substrings such as LIMITED or limits are not MIT declarations")
    void unrelatedSubstringsAreNotMitLicenseDeclarations() {
        assertFalse(containsMitLicenseDeclaration("INCLUDING BUT NOT LIMITED TO THE WARRANTIES"));
        assertFalse(containsMitLicenseDeclaration("connection.stability.hourly_generation_cap limits BYOK"));
        assertTrue(containsMitLicenseDeclaration("MIT License"));
        assertTrue(containsMitLicenseDeclaration("License: MIT"));
        assertTrue(containsMitLicenseDeclaration("mod_license=MIT"));
        assertTrue(containsMitLicenseDeclaration("licensed under the MIT License"));
    }

    @Test
    @DisplayName("LICENSE.txt, gradle.properties, and README declare All Rights Reserved")
    void namedFilesDeclareAllRightsReserved() throws Exception {
        String license = Files.readString(Path.of("LICENSE.txt"));
        assertTrue(license.contains("Copyright (c) 2025-2026 KerkFleet. All rights reserved."));
        assertTrue(license.contains("All rights to copy, modify"));
        assertFalse(containsMitLicenseDeclaration(license));

        String properties = Files.readString(Path.of("gradle.properties"));
        assertTrue(properties.contains("mod_license=All Rights Reserved"));

        String readme = Files.readString(Path.of("README.md"));
        assertTrue(readme.contains("License-All%20Rights%20Reserved"));
        assertTrue(readme.contains("All rights reserved. See [LICENSE.txt](LICENSE.txt)."));
    }

    @Test
    @DisplayName("Source mods.toml still expands the license from gradle.properties")
    void sourceModsTomlUsesModLicensePlaceholder() throws Exception {
        String toml = Files.readString(Path.of("src/main/resources/META-INF/mods.toml"));
        assertTrue(toml.contains("license=\"${mod_license}\""));
    }

    @Test
    @DisplayName("Processed mods.toml declares license All Rights Reserved")
    void processedModsTomlDeclaresAllRightsReserved() throws Exception {
        Path processed = Path.of("build/resources/main/META-INF/mods.toml");
        assertTrue(Files.isRegularFile(processed),
                "Expected processed META-INF/mods.toml at " + processed);
        String toml = Files.readString(processed);
        assertTrue(toml.contains("license=\"All Rights Reserved\""),
                "Processed mods.toml must contain license=\"All Rights Reserved\"");
        assertFalse(containsMitLicenseDeclaration(toml));
    }

    static boolean containsMitLicenseDeclaration(String text) {
        return MIT_LICENSE_DECLARATION.matcher(text).find();
    }
}
