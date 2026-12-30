package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Hosted-token writes preserve the rest of the credentials file.
 */
class CredentialsWriterTest {

    private static final String TOKEN = "hosted-token-value";
    private static final String STABILITY = "stability-key-value";
    private static final String LLM = "llm-key-value";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Saving a token keeps comments, BYOK keys, unknown keys, and order byte-identical")
    void saveKeepsOtherLinesByteIdentical() throws IOException {
        String original = """
                # Keep this file private. Never share it or include it in modpack exports.
                hosted_account_token: "old-token-value"
                stability_api_key: "stability-key-value"
                custom_note: keep-me
                llm_api_key: "llm-key-value"
                # trailing comment
                """;
        Path file = writeOriginal(original);

        CredentialsWriter.Result result = CredentialsWriter.writeHostedAccountToken(tempDir, TOKEN);

        assertTrue(result.success());
        String updated = Files.readString(file);
        assertEquals(original.replace("hosted_account_token: \"old-token-value\"",
                "hosted_account_token: \"" + TOKEN + "\""), updated);
        assertEquals(TOKEN, CredentialsFile.load(tempDir).hostedAccountToken());
        assertEquals(STABILITY, CredentialsFile.load(tempDir).stabilityApiKey());
        assertEquals(LLM, CredentialsFile.load(tempDir).llmApiKey());
        assertNoTempFiles();
    }

    @Test
    @DisplayName("CRLF line endings stay CRLF on every preserved line")
    void savePreservesCrlfLineEndings() throws IOException {
        String original = "# comment\r\nhosted_account_token: \"old-token-value\"\r\n"
                + "stability_api_key: \"stability-key-value\"\r\n"
                + "llm_api_key: \"llm-key-value\"\r\n";
        Path file = tempDir.resolve(CredentialsFile.FILE_NAME);
        Files.write(file, original.getBytes(StandardCharsets.UTF_8));

        assertTrue(CredentialsWriter.writeHostedAccountToken(tempDir, TOKEN).success());

        byte[] expected = original.replace("hosted_account_token: \"old-token-value\"",
                "hosted_account_token: \"" + TOKEN + "\"").getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(expected, Files.readAllBytes(file));
    }

    @Test
    @DisplayName("Missing hosted_account_token is appended without rewriting other lines")
    void appendsMissingTokenKey() throws IOException {
        String original = """
                # Keep this file private. Never share it or include it in modpack exports.
                stability_api_key: "stability-key-value"
                llm_api_key: "llm-key-value"
                extra_key: stay
                """;
        Path file = writeOriginal(original);

        assertTrue(CredentialsWriter.writeHostedAccountToken(tempDir, TOKEN).success());

        String updated = Files.readString(file);
        assertTrue(updated.startsWith(original));
        assertTrue(updated.endsWith("hosted_account_token: \"" + TOKEN + "\"\n"));
        assertEquals(STABILITY, CredentialsFile.load(tempDir).stabilityApiKey());
        assertEquals(LLM, CredentialsFile.load(tempDir).llmApiKey());
        assertEquals(TOKEN, CredentialsFile.load(tempDir).hostedAccountToken());
    }

    @Test
    @DisplayName("Missing credentials file is created from the standard template")
    void createsTemplateWhenMissing() throws IOException {
        Path file = tempDir.resolve(CredentialsFile.FILE_NAME);
        assertFalse(Files.exists(file));

        assertTrue(CredentialsWriter.writeHostedAccountToken(tempDir, TOKEN).success());

        String text = Files.readString(file);
        assertTrue(text.contains("Keep this file private"));
        assertTrue(text.contains("stability_api_key: \"\""));
        assertTrue(text.contains("llm_api_key: \"\""));
        assertEquals(TOKEN, CredentialsFile.load(tempDir).hostedAccountToken());
        assertNoTempFiles();
    }

    @Test
    @DisplayName("Malformed YAML fails and leaves the original bytes unchanged")
    void malformedYamlLeavesFileUnchanged() throws IOException {
        byte[] original = "::: not yaml [[[ hosted_account_token: leaked-secret-value\n"
                .getBytes(StandardCharsets.UTF_8);
        Path file = tempDir.resolve(CredentialsFile.FILE_NAME);
        Files.write(file, original);

        try (LogCapture logs = LogCapture.attach(CredentialsWriter.class)) {
            CredentialsWriter.Result result = CredentialsWriter.writeHostedAccountToken(tempDir, TOKEN);
            assertFalse(result.success());
            assertEquals("malformed", result.reason());
            assertFalse(logs.joined().contains("leaked-secret-value"));
            assertFalse(logs.joined().contains(TOKEN));
        }

        assertArrayEquals(original, Files.readAllBytes(file));
        assertNoTempFiles();
    }

    @Test
    @DisplayName("Non-mapping YAML fails and leaves the original bytes unchanged")
    void nonMappingYamlLeavesFileUnchanged() throws IOException {
        byte[] original = "- just-a-list\n".getBytes(StandardCharsets.UTF_8);
        Path file = tempDir.resolve(CredentialsFile.FILE_NAME);
        Files.write(file, original);

        CredentialsWriter.Result result = CredentialsWriter.writeHostedAccountToken(tempDir, TOKEN);

        assertFalse(result.success());
        assertEquals("not a mapping", result.reason());
        assertArrayEquals(original, Files.readAllBytes(file));
    }

    @Test
    @DisplayName("Unreadable credentials fail and leave the original bytes unchanged")
    void unreadableFileLeavesFileUnchanged() throws IOException {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        String original = """
                hosted_account_token: "hidden-token-value"
                stability_api_key: "hidden-key-value"
                """;
        Path file = writeOriginal(original);
        byte[] before = Files.readAllBytes(file);
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("---------"));
        try (LogCapture logs = LogCapture.attach(CredentialsWriter.class)) {
            CredentialsWriter.Result result = CredentialsWriter.writeHostedAccountToken(tempDir, TOKEN);
            assertFalse(result.success());
            assertEquals("unreadable", result.reason());
            assertFalse(logs.joined().contains("hidden-token-value"));
            assertFalse(logs.joined().contains(TOKEN));
        } finally {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        }
        assertArrayEquals(before, Files.readAllBytes(file));
        assertNoTempFiles();
    }

    @Test
    @DisplayName("Sign out clears only the hosted token")
    void signOutClearsOnlyTheToken() throws IOException {
        String original = """
                # Keep this file private. Never share it or include it in modpack exports.
                hosted_account_token: "hosted-token-value"
                stability_api_key: "stability-key-value"
                llm_api_key: "llm-key-value"
                extra_key: stay
                """;
        Path file = writeOriginal(original);

        assertTrue(CredentialsWriter.clearHostedAccountToken(tempDir).success());

        String updated = Files.readString(file);
        assertEquals(original.replace("hosted_account_token: \"hosted-token-value\"",
                "hosted_account_token: \"\""), updated);
        CredentialsFile loaded = CredentialsFile.load(tempDir);
        assertEquals("", loaded.hostedAccountToken());
        assertEquals(STABILITY, loaded.stabilityApiKey());
        assertEquals(LLM, loaded.llmApiKey());
        assertFalse(loaded.hasHostedAccountToken());
    }

    @Test
    @DisplayName("Failed move leaves the original file intact and removes the temp file")
    void failedMoveLeavesOriginalAndRemovesTemp() throws IOException {
        String original = """
                hosted_account_token: "old-token-value"
                stability_api_key: "stability-key-value"
                llm_api_key: "llm-key-value"
                """;
        Path file = writeOriginal(original);
        byte[] before = Files.readAllBytes(file);
        CredentialsWriter writer = new CredentialsWriter((temp, destination) -> {
            throw new IOException("simulated move failure");
        });

        CredentialsWriter.Result result = writer.write(tempDir, TOKEN);

        assertFalse(result.success());
        assertEquals("not writable", result.reason());
        assertArrayEquals(before, Files.readAllBytes(file));
        assertNoTempFiles();
    }

    @Test
    @DisplayName("Unsafe token values are rejected without writing")
    void unsafeTokenIsRejected() throws IOException {
        String original = """
                hosted_account_token: "old-token-value"
                stability_api_key: "stability-key-value"
                """;
        Path file = writeOriginal(original);
        byte[] before = Files.readAllBytes(file);

        CredentialsWriter.Result spaced = CredentialsWriter.writeHostedAccountToken(tempDir, "bad token");
        CredentialsWriter.Result quoted = CredentialsWriter.writeHostedAccountToken(tempDir, "bad\"token");

        assertFalse(spaced.success());
        assertFalse(quoted.success());
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @Test
    @DisplayName("Indented hosted_account_token keys are preserved")
    void indentedTokenKeyIsPreserved() throws IOException {
        String original = """
                nested:
                  hosted_account_token: nested-value
                stability_api_key: "stability-key-value"
                """;
        Path file = writeOriginal(original);

        assertTrue(CredentialsWriter.writeHostedAccountToken(tempDir, TOKEN).success());

        String updated = Files.readString(file);
        assertTrue(updated.contains("  hosted_account_token: nested-value"));
        assertTrue(updated.contains("hosted_account_token: \"" + TOKEN + "\""));
        assertEquals(STABILITY, CredentialsFile.load(tempDir).stabilityApiKey());
    }

    private Path writeOriginal(String original) throws IOException {
        Path file = tempDir.resolve(CredentialsFile.FILE_NAME);
        Files.writeString(file, original);
        return file;
    }

    private void assertNoTempFiles() throws IOException {
        List<String> names = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(tempDir)) {
            for (Path child : stream) {
                names.add(child.getFileName().toString());
            }
        }
        assertEquals(List.of(CredentialsFile.FILE_NAME), names);
    }
}
