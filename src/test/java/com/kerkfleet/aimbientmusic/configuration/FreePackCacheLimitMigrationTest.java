package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Catalog cache default 0, optional cap, and one-time 250 MB migration.
 */
class FreePackCacheLimitMigrationTest {

    @TempDir
    Path tempDir;

    private Path configFile;
    private Path defaultsFile;
    private YamlConfigurationManager configManager;

    @BeforeEach
    void setUp() throws IOException {
        ConnectionConfig.resetWarnFlagsForTests();
        configFile = tempDir.resolve("aimbient-music.yml");
        defaultsFile = tempDir.resolve("music-config-defaults.yml");
        copyBundledDefaults(defaultsFile);
    }

    @AfterEach
    void tearDown() throws IOException {
        if (configManager != null) {
            configManager.shutdown();
        }
        if (Files.exists(configFile) && posixSupported()) {
            Files.setPosixFilePermissions(configFile, PosixFilePermissions.fromString("rw-------"));
        }
    }

    @Test
    @DisplayName("Default config has free_pack_cache_mb 0")
    void defaultConfigHasUnlimitedCache() throws Exception {
        String defaults = Files.readString(defaultsFile);
        assertTrue(defaults.contains("free_pack_cache_mb: 0"), defaults);
        assertTrue(defaults.contains("free_pack_cache_limit_migrated: false"), defaults);
        configManager = newManager();
        ConnectionConfig connection = ConnectionConfig.load(configManager);
        assertEquals(0, connection.freePackCacheMb());
        assertEquals(200, connection.sessionCacheMb());
        assertEquals(500, configManager.getConfig(MusicConfigDefaults.Library.MAX_CACHE_MB));
    }

    @Test
    @DisplayName("Zero is accepted as unlimited without a WARN")
    void zeroIsAcceptedAsUnlimited() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  free_pack_cache_mb: 0
                  free_pack_cache_limit_migrated: true
                """);
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(ConnectionConfig.class)) {
            assertEquals(0, ConnectionConfig.load(configManager).freePackCacheMb());
            assertFalse(logs.joined().contains("free_pack_cache_mb"));
        }
    }

    @Test
    @DisplayName("Old default 250 with no marker migrates to 0 and saves once")
    void oldDefault250MigratesToUnlimitedOnce() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  free_pack_cache_mb: 250
                """);
        configManager = newManager();
        ConnectionConfig first = ConnectionConfig.load(configManager);
        assertEquals(0, first.freePackCacheMb());
        String saved = Files.readString(configFile);
        assertTrue(saved.contains("free_pack_cache_mb: 0"), saved);
        assertTrue(saved.contains("free_pack_cache_limit_migrated: true"), saved);
        assertEquals(Boolean.TRUE,
                configManager.getConfig(MusicConfigDefaults.Connection.FREE_PACK_CACHE_LIMIT_MIGRATED));

        ConnectionConfig second = ConnectionConfig.load(configManager);
        assertEquals(0, second.freePackCacheMb());
        assertEquals(saved, Files.readString(configFile));
    }

    @Test
    @DisplayName("A player cap of 100 is kept and the marker is written")
    void customCap100IsKept() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  free_pack_cache_mb: 100
                """);
        configManager = newManager();
        ConnectionConfig connection = ConnectionConfig.load(configManager);
        assertEquals(100, connection.freePackCacheMb());
        String saved = Files.readString(configFile);
        assertTrue(saved.contains("free_pack_cache_mb: 100"), saved);
        assertTrue(saved.contains("free_pack_cache_limit_migrated: true"), saved);
        assertEquals(200, connection.sessionCacheMb());
    }

    @Test
    @DisplayName("A missing cache key migrates to 0 and writes the marker")
    void missingCacheKeyMigratesToUnlimited() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                """);
        configManager = newManager();
        ConnectionConfig connection = ConnectionConfig.load(configManager);
        assertEquals(0, connection.freePackCacheMb());
        String saved = Files.readString(configFile);
        assertTrue(saved.contains("free_pack_cache_mb: 0"), saved);
        assertTrue(saved.contains("free_pack_cache_limit_migrated: true"), saved);
    }

    @Test
    @DisplayName("After migration a player may set 250 and it is kept")
    void postMigration250IsKept() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  free_pack_cache_mb: 250
                  free_pack_cache_limit_migrated: true
                """);
        configManager = newManager();
        ConnectionConfig connection = ConnectionConfig.load(configManager);
        assertEquals(250, connection.freePackCacheMb());
        String saved = Files.readString(configFile);
        assertTrue(saved.contains("free_pack_cache_mb: 250"), saved);
        assertTrue(saved.contains("free_pack_cache_limit_migrated: true"), saved);
    }

    @Test
    @DisplayName("Invalid or negative cache values become unlimited with a WARN")
    void invalidOrNegativeBecomesUnlimitedWithWarn() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  free_pack_cache_mb: -4
                  free_pack_cache_limit_migrated: true
                """);
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(ConnectionConfig.class)) {
            assertEquals(0, ConnectionConfig.load(configManager).freePackCacheMb());
            assertTrue(logs.joined().contains("Invalid connection.free_pack_cache_mb"));
            assertTrue(logs.warnCount() >= 1);
        }
        configManager.shutdown();

        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  free_pack_cache_mb: "nope"
                  free_pack_cache_limit_migrated: true
                """);
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(ConnectionConfig.class)) {
            assertEquals(0, ConnectionConfig.load(configManager).freePackCacheMb());
            assertTrue(logs.joined().contains("Invalid connection.free_pack_cache_mb"));
        }
        configManager.shutdown();

        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  free_pack_cache_mb: 1.5
                  free_pack_cache_limit_migrated: true
                """);
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(ConnectionConfig.class)) {
            assertEquals(0, ConnectionConfig.load(configManager).freePackCacheMb());
            assertTrue(logs.joined().contains("Invalid connection.free_pack_cache_mb"));
        }
    }

    @Test
    @DisplayName("Read-only config applies the migrated value in memory with a WARN")
    void readOnlyConfigUsesMigratedValueInMemory() throws IOException {
        if (!posixSupported()) {
            return;
        }
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  free_pack_cache_mb: 250
                """);
        Files.setPosixFilePermissions(configFile, PosixFilePermissions.fromString("r--------"));
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(ConnectionConfig.class)) {
            ConnectionConfig connection = ConnectionConfig.load(configManager);
            assertEquals(0, connection.freePackCacheMb());
            assertTrue(logs.joined().contains("Could not save connection.free_pack_cache_limit_migrated"));
            assertTrue(logs.warnCount() >= 1);
        } finally {
            Files.setPosixFilePermissions(configFile, PosixFilePermissions.fromString("rw-------"));
        }
        String disk = Files.readString(configFile);
        assertTrue(disk.contains("free_pack_cache_mb: 250"), disk);
        assertFalse(disk.contains("free_pack_cache_limit_migrated: true"), disk);
    }

    private YamlConfigurationManager newManager() {
        return new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
    }

    private static boolean posixSupported() {
        return FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = FreePackCacheLimitMigrationTest.class
                .getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }
}
