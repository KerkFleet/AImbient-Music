package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.CredentialsFile;
import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.remote.llm.LlmDirector;

/**
 * BYOK session start logs whether the optional LLM director loaded a key.
 * Tests use temp config files only; they never call a live LLM.
 */
class ByokLlmStartupLogTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-26T00:00:00Z"), ZoneOffset.UTC);
    private static final String DUMMY_LLM_KEY = "dummy-llm-api-key-never-log";
    private static final String ENABLED_PREFIX = "BYOK LLM director: enabled (model=";
    private static final String DISABLED_LINE =
            "BYOK LLM director: disabled (no llm_api_key in config/aimbient-music-credentials.yml)";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("BYOK session start logs enabled with the configured model name")
    void enabledLineIncludesModelName() throws Exception {
        try (LogCapture logs = LogCapture.attach(ProductionMusicRuntime.class);
                FixtureRuntime runtime = start("""
                        connection:
                          mode: byok_stability
                          llm_base_url: "http://127.0.0.1:9/v1/chat/completions"
                          llm_model: "local-test-model"
                        """, DUMMY_LLM_KEY)) {
            runtime.runtime.startSession();
            String captured = logs.joined();
            assertTrue(captured.contains("INFO:" + ENABLED_PREFIX + "local-test-model)"), captured);
            assertEquals(1, countLines(logs, ENABLED_PREFIX), captured);
            assertFalse(captured.contains(DISABLED_LINE), captured);
            assertFalse(captured.contains(DUMMY_LLM_KEY), captured);
        }
    }

    @Test
    @DisplayName("BYOK session start logs disabled when llm_api_key is blank")
    void disabledLineWhenKeyBlank() throws Exception {
        try (LogCapture logs = LogCapture.attach(ProductionMusicRuntime.class);
                FixtureRuntime runtime = start("""
                        connection:
                          mode: byok_stability
                          llm_base_url: "http://127.0.0.1:9/v1/chat/completions"
                          llm_model: "local-test-model"
                        """, "")) {
            runtime.runtime.startSession();
            String captured = logs.joined();
            assertTrue(captured.contains("INFO:" + DISABLED_LINE), captured);
            assertEquals(1, countLines(logs, DISABLED_LINE), captured);
            assertFalse(captured.contains(ENABLED_PREFIX), captured);
        }
    }

    @Test
    @DisplayName("Dummy llm_api_key never appears in BYOK startup logs")
    void dummyLlmKeyNeverAppearsInStartupLogs() throws Exception {
        try (LogCapture runtimeLogs = LogCapture.attach(ProductionMusicRuntime.class);
                LogCapture credentialsLogs = LogCapture.attach(CredentialsFile.class);
                LogCapture directorLogs = LogCapture.attach(LlmDirector.class);
                FixtureRuntime runtime = start("""
                        connection:
                          mode: byok_stability
                          llm_base_url: "http://127.0.0.1:9/v1/chat/completions"
                          llm_model: "local-test-model"
                        """, DUMMY_LLM_KEY)) {
            runtime.runtime.startSession();
            String captured = runtimeLogs.joined() + "\n" + credentialsLogs.joined()
                    + "\n" + directorLogs.joined();
            assertTrue(runtimeLogs.joined().contains(ENABLED_PREFIX + "local-test-model)"), captured);
            assertFalse(captured.contains(DUMMY_LLM_KEY), captured);
            assertFalse(captured.contains("llm_api_key: " + DUMMY_LLM_KEY), captured);
            assertFalse(captured.contains("llm_api_key=" + DUMMY_LLM_KEY), captured);
        }
    }

    private FixtureRuntime start(String config, String llmApiKey) throws IOException {
        Path defaults = tempDir.resolve("music-config-defaults.yml");
        Path configFile = tempDir.resolve("aimbient-music.yml");
        copyDefaults(defaults);
        Files.writeString(configFile, config);
        Files.writeString(tempDir.resolve("aimbient-music-credentials.yml"), """
                hosted_account_token: ""
                stability_api_key: "wiring-test-key"
                llm_api_key: "%s"
                """.formatted(llmApiKey));
        YamlConfigurationManager manager = new YamlConfigurationManager(
                configFile, defaults, mock(IMusicEventBus.class));
        ProductionMusicRuntime runtime = new ProductionMusicRuntime(
                tempDir,
                manager,
                CLOCK,
                null,
                null,
                URI.create("http://127.0.0.1:1"));
        return new FixtureRuntime(manager, runtime);
    }

    private static long countLines(LogCapture logs, String fragment) {
        return logs.messages().stream().filter(line -> line.contains(fragment)).count();
    }

    private static void copyDefaults(Path destination) throws IOException {
        try (InputStream input = ByokLlmStartupLogTest.class.getResourceAsStream(
                "/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }

    private static final class FixtureRuntime implements AutoCloseable {
        final YamlConfigurationManager manager;
        final ProductionMusicRuntime runtime;

        FixtureRuntime(YamlConfigurationManager manager, ProductionMusicRuntime runtime) {
            this.manager = manager;
            this.runtime = runtime;
        }

        @Override
        public void close() {
            runtime.close();
            manager.shutdown();
        }
    }
}
