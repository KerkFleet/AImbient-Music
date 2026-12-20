package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Credentials template, POSIX permissions, and legacy API-key warning (Spec DW-2).
 */
class CredentialsFileTest {

    private static final String LEGACY_KEY = "legacy-secret-key-never-log";

    @TempDir
    Path tempDir;

    @BeforeEach
    void resetFlags() {
        ConnectionConfig.resetWarnFlagsForTests();
    }

    @Test
    @DisplayName("First run writes a commented template with empty values")
    void firstRunWritesEmptyTemplate() throws IOException {
        CredentialsFile credentials = CredentialsFile.load(tempDir);

        Path file = tempDir.resolve(CredentialsFile.FILE_NAME);
        assertTrue(Files.isRegularFile(file));
        String text = Files.readString(file);
        assertTrue(text.contains("hosted_account_token:"));
        assertTrue(text.contains("stability_api_key:"));
        assertTrue(text.contains("llm_api_key:"));
        assertTrue(text.contains("Keep this file private"));
        assertEquals("", credentials.hostedAccountToken());
        assertEquals("", credentials.stabilityApiKey());
        assertEquals("", credentials.llmApiKey());
        assertFalse(credentials.hasHostedAccountToken());
        assertFalse(credentials.hasStabilityApiKey());
        assertFalse(credentials.hasLlmApiKey());
    }

    @Test
    @DisplayName("Loads hosted token and Stability key from the credentials file")
    void loadsCredentialValues() throws IOException {
        Files.writeString(tempDir.resolve(CredentialsFile.FILE_NAME), """
                hosted_account_token: "hosted-token-value"
                stability_api_key: "stability-key-value"
                llm_api_key: "llm-key-value"
                """);

        CredentialsFile credentials = CredentialsFile.load(tempDir);

        assertEquals("hosted-token-value", credentials.hostedAccountToken());
        assertEquals("stability-key-value", credentials.stabilityApiKey());
        assertEquals("llm-key-value", credentials.llmApiKey());
        assertTrue(credentials.hasLlmApiKey());
    }

    @Test
    @DisplayName("Missing, blank, or unreadable llm_api_key is treated as empty")
    void missingBlankOrUnreadableLlmKeyIsEmpty() throws IOException {
        Files.writeString(tempDir.resolve(CredentialsFile.FILE_NAME), """
                hosted_account_token: ""
                stability_api_key: "stability-key-value"
                """);
        CredentialsFile missing = CredentialsFile.load(tempDir);
        assertEquals("stability-key-value", missing.stabilityApiKey());
        assertEquals("", missing.llmApiKey());
        assertFalse(missing.hasLlmApiKey());

        Files.writeString(tempDir.resolve(CredentialsFile.FILE_NAME), """
                stability_api_key: "stability-key-value"
                llm_api_key: "   "
                """);
        CredentialsFile blank = CredentialsFile.load(tempDir);
        assertEquals("", blank.llmApiKey());

        Files.writeString(tempDir.resolve(CredentialsFile.FILE_NAME), """
                stability_api_key: "stability-key-value"
                llm_api_key:
                  nested: unreadable-llm-secret
                """);
        CredentialsFile unreadableField = CredentialsFile.load(tempDir);
        assertEquals("stability-key-value", unreadableField.stabilityApiKey());
        assertEquals("", unreadableField.llmApiKey());
    }

    @Test
    @DisplayName("POSIX credentials files are owner-read/write only")
    void setsOwnerOnlyPermissionsOnPosix() throws IOException {
        CredentialsFile.load(tempDir);
        Path file = tempDir.resolve(CredentialsFile.FILE_NAME);
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(file);
        assertEquals(PosixFilePermissions.fromString("rw-------"), permissions);
    }

    @Test
    @DisplayName("Unreadable or malformed credentials are treated as empty with one WARN and no contents")
    void unreadableOrMalformedIsEmptyWithoutContents() throws IOException {
        Path file = tempDir.resolve(CredentialsFile.FILE_NAME);
        Files.writeString(file, "::: not yaml [[[ hosted_account_token: leaked-secret-value\n");
        try (LogCapture logs = LogCapture.attach(CredentialsFile.class)) {
            CredentialsFile malformed = CredentialsFile.load(tempDir);
            assertEquals("", malformed.hostedAccountToken());
            assertEquals(1, logs.warnCount());
            assertFalse(logs.joined().contains("leaked-secret-value"));
        }

        Files.writeString(file, """
                hosted_account_token: "hidden-token-value"
                stability_api_key: "hidden-key-value"
                """);
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("---------"));
            try (LogCapture logs = LogCapture.attach(CredentialsFile.class)) {
                CredentialsFile unreadable = CredentialsFile.load(tempDir);
                assertEquals("", unreadable.hostedAccountToken());
                assertEquals("", unreadable.stabilityApiKey());
                assertEquals("", unreadable.llmApiKey());
                assertEquals(1, logs.warnCount());
                assertFalse(logs.joined().contains("hidden-token-value"));
                assertFalse(logs.joined().contains("hidden-key-value"));
            } finally {
                Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
            }
        }
    }

    @Test
    @DisplayName("Read-only config directory warns once and does not crash")
    void readOnlyConfigDirectoryWarnsOnce() throws IOException {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        Path configDir = tempDir.resolve("readonly-config");
        Files.createDirectories(configDir);
        Files.setPosixFilePermissions(configDir, PosixFilePermissions.fromString("r-xr-xr-x"));
        try (LogCapture logs = LogCapture.attach(CredentialsFile.class)) {
            CredentialsFile credentials = CredentialsFile.load(configDir);
            assertEquals("", credentials.hostedAccountToken());
            assertEquals(1, logs.warnCount());
        } finally {
            Files.setPosixFilePermissions(configDir, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    @DisplayName("Legacy auth.api_key is ignored with one WARN that omits the value")
    void legacyApiKeyWarnsWithoutPrintingValue() throws IOException {
        Path configFile = tempDir.resolve("aimbient-music.yml");
        Path defaultsFile = tempDir.resolve("defaults.yml");
        Files.writeString(defaultsFile, """
                connection:
                  mode: hosted
                  server_url: ""
                  free_pack_catalog_url: ""
                  free_pack_cache_mb: 250
                  session_cache_mb: 200
                music_system:
                  server:
                    auth:
                      api_key: ""
                """);
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                music_system:
                  server:
                    current_url: "https://legacy.example.invalid"
                    auth:
                      api_key: "%s"
                """.formatted(LEGACY_KEY));
        YamlConfigurationManager manager = new YamlConfigurationManager(
                configFile, defaultsFile, mock(IMusicEventBus.class));
        try (LogCapture connectionLogs = LogCapture.attach(ConnectionConfig.class);
                LogCapture credentialLogs = LogCapture.attach(CredentialsFile.class)) {
            ConnectionConfig connection = ConnectionConfig.load(manager);
            CredentialsFile.load(tempDir);
            assertEquals(ConnectionMode.HOSTED, connection.mode());
            String captured = connectionLogs.joined() + "\n" + credentialLogs.joined();
            assertTrue(captured.contains("aimbient-music-credentials.yml"));
            assertEquals(1, connectionLogs.warnCount());
            assertFalse(captured.contains(LEGACY_KEY));
        } finally {
            manager.shutdown();
        }
    }
}
