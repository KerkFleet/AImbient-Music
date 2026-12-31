package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityUris;

/**
 * YAML coverage for connection mode, URLs, and cache caps (Spec DW-1).
 */
class ConnectionConfigTest {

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
    void tearDown() {
        if (configManager != null) {
            configManager.shutdown();
        }
    }

    @Test
    @DisplayName("Fresh config defaults connection.mode to hosted and cache caps to 0/200")
    void freshConfigDefaultsToHosted() throws Exception {
        configManager = newManager();

        ConnectionConfig connection = ConnectionConfig.load(configManager);

        assertEquals(ConnectionMode.HOSTED, connection.mode());
        assertEquals(0, connection.freePackCacheMb());
        assertEquals(200, connection.sessionCacheMb());
        assertEquals("https://api.aimbientmusic.com", connection.serverUrl().orElseThrow().toString());
        assertEquals("https://cdn.aimbientmusic.com/free-pack/catalog.json",
                connection.freePackCatalogUrl().orElseThrow().toString());
        assertEquals("https://api.openai.com/v1/chat/completions", connection.llmBaseUrl().toString());
        assertEquals(HostAllowlist.DEFAULT_SERVER_URL, ConnectionConfig.DEFAULT_SERVER_URL);
        assertEquals(HostAllowlist.DEFAULT_FREE_PACK_CATALOG_URL, ConnectionConfig.DEFAULT_FREE_PACK_CATALOG_URL);
        assertTrue(defaultsFileContainsProductionHosts());
        assertEquals("gpt-6-luna", connection.llmModel());
        assertEquals("hosted", configManager.getConfig(MusicConfigDefaults.Connection.MODE));
        assertEquals(FreePackDownloadConsent.UNSET, connection.freePackDownloadConsent());
        assertTrue(connection.needsFreePackDownloadConsent());
        assertFalse(connection.allowsFreePackDownload());
        assertEquals("unset",
                configManager.getConfig(MusicConfigDefaults.Connection.FREE_PACK_DOWNLOAD_CONSENT));
        assertEquals(0, configManager.getConfig(MusicConfigDefaults.Connection.FREE_PACK_CACHE_MB));
        assertEquals(200, configManager.getConfig(MusicConfigDefaults.Connection.SESSION_CACHE_MB));
        String defaults = Files.readString(defaultsFile);
        assertTrue(defaults.contains("mode: hosted"));
        assertTrue(defaults.contains("free_pack_download_consent: unset"));
        assertTrue(defaults.contains("free_pack_cache_mb: 0"));
        assertTrue(defaults.contains("0 = no limit (default)"));
        assertTrue(defaults.contains("session_cache_mb: 200"));
        assertFalse(defaults.contains("hosted_account_token"));
        assertFalse(defaults.contains("stability_api_key"));
        assertFalse(defaults.contains("llm_api_key"));
        assertTrue(defaults.contains("llm_base_url:"));
        assertTrue(defaults.contains("llm_model:"));
        assertEquals(ConnectionConfig.DEFAULT_STABILITY_MODEL, connection.stabilityModel());
        assertEquals(StabilityUris.MODEL_STABLE_AUDIO_3, ConnectionConfig.DEFAULT_STABILITY_MODEL);
        assertEquals(StabilityUris.MODEL_STABLE_AUDIO_2_5, ConnectionConfig.STABLE_AUDIO_2_5_MODEL);
        assertEquals("stable-audio-3",
                configManager.getConfig(MusicConfigDefaults.Connection.STABILITY_MODEL));
        assertTrue(defaults.contains("stability:"));
        assertTrue(defaults.contains("model: \"stable-audio-3\""));
        assertFalse(defaults.contains("connection.stability.model"));
    }

    @Test
    @DisplayName("Blank LLM URL and model fall back to the OpenAI defaults")
    void blankLlmSettingsUseDefaults() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: byok_stability
                  llm_base_url: ""
                  llm_model: "  "
                """);
        configManager = newManager();
        ConnectionConfig connection = ConnectionConfig.load(configManager);
        assertEquals("https://api.openai.com/v1/chat/completions", connection.llmBaseUrl().toString());
        assertEquals("gpt-6-luna", connection.llmModel());
    }

    @Test
    @DisplayName("Custom localhost LLM URL and model load from YAML")
    void customLlmSettingsLoadFromYaml() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: byok_stability
                  llm_base_url: "http://127.0.0.1:9/v1/chat/completions"
                  llm_model: "local-test-model"
                """);
        configManager = newManager();
        ConnectionConfig connection = ConnectionConfig.load(configManager);
        assertEquals("http://127.0.0.1:9/v1/chat/completions", connection.llmBaseUrl().toString());
        assertEquals("local-test-model", connection.llmModel());
    }

    @Test
    @DisplayName("Missing Stable Audio model uses stable-audio-3")
    void missingStabilityModelUsesDefault() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: byok_stability
                """);
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(ConnectionConfig.class)) {
            assertEquals("stable-audio-3", ConnectionConfig.load(configManager).stabilityModel());
            assertFalse(logs.joined().contains("Unknown connection.stability.model"));
        }
    }

    @Test
    @DisplayName("Unknown Stable Audio model falls back to stable-audio-3 with one WARN")
    void unknownStabilityModelFallsBack() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: byok_stability
                  stability:
                    model: "stable-audio-9"
                """);
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(ConnectionConfig.class)) {
            assertEquals("stable-audio-3", ConnectionConfig.load(configManager).stabilityModel());
            assertEquals(1, logs.warnCount());
            assertTrue(logs.joined().contains("Unknown connection.stability.model"));
        }
    }

    @Test
    @DisplayName("Custom stable-audio-2.5 survives a later save")
    void customStabilityModelSurvivesLaterSave() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: byok_stability
                  stability:
                    model: "stable-audio-2.5"
                """);
        configManager = newManager();
        assertEquals("stable-audio-2.5", ConnectionConfig.load(configManager).stabilityModel());
        configManager.updateConfig(MusicConfigDefaults.Player.GENERATION_FREQUENCY, 40);

        String saved = Files.readString(configFile);
        assertTrue(saved.contains("stability:"), saved);
        assertTrue(saved.contains("stable-audio-2.5"), saved);
        assertFalse(saved.contains("connection.stability.model"), saved);
        assertTrue(saved.contains("generation_frequency: 40"), saved);

        configManager.shutdown();
        configManager = newManager();
        assertEquals("stable-audio-2.5", ConnectionConfig.load(configManager).stabilityModel());
        assertEquals(40, configManager.getConfig(MusicConfigDefaults.Player.GENERATION_FREQUENCY));
    }

    @Test
    @DisplayName("A save writes hourly_generation_cap under connection.stability")
    void saveWritesHourlyGenerationCapUnderStability() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: byok_stability
                  stability:
                    model: "stable-audio-2.5"
                    hourly_generation_cap: 7
                """);
        configManager = newManager();
        assertEquals(7, configManager.getConfig(MusicConfigDefaults.Connection.HOURLY_GENERATION_CAP));
        configManager.updateConfig(MusicConfigDefaults.Player.GENERATION_FREQUENCY, 40);

        String saved = Files.readString(configFile);
        assertTrue(saved.contains("stability:"), saved);
        assertTrue(saved.contains("hourly_generation_cap: 7"), saved);
        assertFalse(saved.contains("connection.stability.hourly_generation_cap"), saved);
        int modelAt = saved.indexOf("model:");
        int capAt = saved.indexOf("hourly_generation_cap:");
        assertTrue(modelAt >= 0 && capAt > modelAt, saved);

        configManager.shutdown();
        configManager = newManager();
        assertEquals(7, configManager.getConfig(MusicConfigDefaults.Connection.HOURLY_GENERATION_CAP));
        assertEquals("stable-audio-2.5", ConnectionConfig.load(configManager).stabilityModel());
    }

    @Test
    @DisplayName("byok_stability and local_only parse from YAML")
    void parsesNamedModes() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: byok_stability
                """);
        configManager = newManager();
        assertEquals(ConnectionMode.BYOK_STABILITY, ConnectionConfig.load(configManager).mode());
        configManager.shutdown();

        Files.writeString(configFile, """
                connection:
                  mode: local_only
                """);
        configManager = newManager();
        ConnectionConfig local = ConnectionConfig.load(configManager);
        assertEquals(ConnectionMode.LOCAL_ONLY, local.mode());
        assertTrue(local.treatedAsOffline());
    }

    @Test
    @DisplayName("Unknown connection.mode falls back to hosted with one WARN")
    void unknownModeFallsBackToHosted() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: spaceship
                """);
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(ConnectionConfig.class)) {
            ConnectionConfig connection = ConnectionConfig.load(configManager);
            assertEquals(ConnectionMode.HOSTED, connection.mode());
            assertEquals(1, logs.warnCount());
            assertTrue(logs.joined().contains("Unknown connection.mode"));
        }
    }

    @Test
    @DisplayName("Missing connection.mode falls back to hosted with one WARN")
    void missingModeFallsBackToHosted() throws IOException {
        Files.writeString(defaultsFile, """
                library:
                  max_cache_mb: 500
                """);
        Files.writeString(configFile, """
                library:
                  max_cache_mb: 500
                """);
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(ConnectionConfig.class)) {
            ConnectionConfig connection = ConnectionConfig.load(configManager);
            assertEquals(ConnectionMode.HOSTED, connection.mode());
            assertEquals(1, logs.warnCount());
            assertTrue(logs.joined().contains("connection.mode is missing"));
        }
    }

    @Test
    @DisplayName("Non-allowlisted YAML URLs fall back to hardcoded production defaults")
    void rejectsNonAllowlistedYamlUrls() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  server_url: "http://example.invalid/api"
                  free_pack_catalog_url: "ftp://cdn.example.invalid/catalog.json"
                """);
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(ConnectionConfig.class)) {
            ConnectionConfig connection = ConnectionConfig.load(configManager);
            assertEquals("https://api.aimbientmusic.com", connection.serverUrl().orElseThrow().toString());
            assertEquals("https://cdn.aimbientmusic.com/free-pack/catalog.json",
                    connection.freePackCatalogUrl().orElseThrow().toString());
            assertFalse(connection.treatedAsOffline());
            assertTrue(logs.joined().contains("Rejected connection.server_url"));
            assertTrue(logs.joined().contains("Rejected connection.free_pack_catalog_url"));
        }
    }

    @Test
    @DisplayName("YAML endpoint overrides are ignored except loopback URLs in tests")
    void yamlEndpointOverridesAreIgnoredExceptLoopback() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  server_url: "https://api.openai.com"
                  free_pack_catalog_url: "http://127.0.0.1:8080/catalog.json"
                  llm_base_url: "https://api.stability.ai/v1/chat/completions"
                """);
        configManager = newManager();
        ConnectionConfig connection = ConnectionConfig.load(configManager);
        assertEquals("https://api.aimbientmusic.com", connection.serverUrl().orElseThrow().toString());
        assertEquals("http://127.0.0.1:8080/catalog.json",
                connection.freePackCatalogUrl().orElseThrow().toString());
        assertEquals("https://api.openai.com/v1/chat/completions", connection.llmBaseUrl().toString());
        assertFalse(connection.treatedAsOffline());

        assertTrue(ConnectionUrls.parse("http://localhost:9/catalog.json").isPresent());
        assertTrue(ConnectionUrls.parse("https://cdn.aimbientmusic.com/pack.json").isPresent());
        assertTrue(ConnectionUrls.parse("https://evil.example/pack.json").isEmpty());
        assertTrue(ConnectionUrls.parse("http://example.invalid").isEmpty());
    }

    @Test
    @DisplayName("Hardcoded Java defaults supply production hosts when YAML endpoints are blank")
    void blankYamlEndpointsUseHardcodedJavaDefaults() throws IOException {
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  server_url: ""
                  free_pack_catalog_url: ""
                  llm_base_url: ""
                """);
        configManager = newManager();
        ConnectionConfig connection = ConnectionConfig.load(configManager);
        assertEquals(HostAllowlist.DEFAULT_SERVER_URL, connection.serverUrl().orElseThrow());
        assertEquals(HostAllowlist.DEFAULT_FREE_PACK_CATALOG_URL, connection.freePackCatalogUrl().orElseThrow());
        assertEquals(HostAllowlist.DEFAULT_LLM_BASE_URL, connection.llmBaseUrl());
        assertEquals(HostAllowlist.DEFAULT_STABILITY_ORIGIN, StabilityUris.PRODUCTION_ORIGIN);
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/configuration/HostAllowlist.java"));
        assertTrue(source.contains("api.aimbientmusic.com"));
        assertTrue(source.contains("cdn.aimbientmusic.com"));
        assertTrue(source.contains("api.stability.ai"));
        assertTrue(source.contains("api.openai.com"));
    }

    private YamlConfigurationManager newManager() {
        return new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
    }

    private boolean defaultsFileContainsProductionHosts() throws IOException {
        String defaults = Files.readString(defaultsFile);
        return defaults.contains("https://api.aimbientmusic.com")
                && defaults.contains("https://cdn.aimbientmusic.com/free-pack/catalog.json")
                && defaults.contains("https://api.openai.com/v1/chat/completions");
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = ConnectionConfigTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }
}
