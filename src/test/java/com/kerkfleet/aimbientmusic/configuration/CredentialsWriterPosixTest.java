package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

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

/**
 * POSIX owner-only permissions after hosted-token save and sign out.
 */
class CredentialsWriterPosixTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void requirePosix() {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
    }

    @Test
    @DisplayName("Save tightens a world-readable credentials file to owner read/write")
    void saveSetsOwnerOnlyPermissions() throws IOException {
        Path file = writeWidePermissionsFile();

        assertTrue(CredentialsWriter.writeHostedAccountToken(tempDir, "hosted-token-value").success());

        assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(file));
    }

    @Test
    @DisplayName("Sign out tightens a world-readable credentials file to owner read/write")
    void signOutSetsOwnerOnlyPermissions() throws IOException {
        Path file = writeWidePermissionsFile();
        assertTrue(CredentialsWriter.writeHostedAccountToken(tempDir, "hosted-token-value").success());
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-rw-rw-"));

        assertTrue(CredentialsWriter.clearHostedAccountToken(tempDir).success());

        Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(file);
        assertEquals(PosixFilePermissions.fromString("rw-------"), permissions);
        assertEquals("", CredentialsFile.load(tempDir).hostedAccountToken());
        assertEquals("stability-key-value", CredentialsFile.load(tempDir).stabilityApiKey());
    }

    private Path writeWidePermissionsFile() throws IOException {
        Path file = tempDir.resolve(CredentialsFile.FILE_NAME);
        Files.writeString(file, """
                hosted_account_token: ""
                stability_api_key: "stability-key-value"
                llm_api_key: "llm-key-value"
                """);
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-rw-rw-"));
        return file;
    }
}
