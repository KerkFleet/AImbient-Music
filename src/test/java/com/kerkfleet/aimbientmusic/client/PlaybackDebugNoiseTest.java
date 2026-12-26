package com.kerkfleet.aimbientmusic.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.client.events.ClientEvents;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;

/**
 * Default debug flags keep per-second tick, gather, and biome-tag lines quiet.
 */
class PlaybackDebugNoiseTest {

    @Test
    @DisplayName("enable_logging true with default component flags emits no per-second spam")
    void enableLoggingWithDefaultComponentFlagsStaysQuiet() {
        IConfigurationManager config = debugConfig(true, false, false);
        try (LogCapture ticks = LogCapture.attach(AImbientMusic.class);
                LogCapture gather = LogCapture.attach(MinecraftGameStateGatherer.class)) {
            Set<String> previous = Set.of();
            for (int i = 1; i <= 5; i++) {
                ClientEvents.logDirectorTickIfEnabled(
                        config, i, i == 1 ? 0L : 1_000L * (i - 1), 1_000L * i);
                MinecraftGameStateGatherer.logGatherIfEnabled(config);
                previous = MinecraftGameStateGatherer.logBiomeTagsIfNeeded(
                        config, Set.of("minecraft:is_forest"), previous);
            }
            String captured = ticks.joined() + "\n" + gather.joined();
            assertFalse(captured.contains("Music System Tick"), captured);
            assertFalse(captured.contains("Gathering Minecraft raw game state"), captured);
            assertFalse(captured.contains("Found "), captured);
            long biomeChanges = gather.messages().stream()
                    .filter(line -> line.contains("Biome tags changed"))
                    .count();
            assertTrue(biomeChanges <= 1, captured);
        }
    }

    @Test
    @DisplayName("Component flags restore tick, gather, and biome-tag debug lines")
    void componentFlagsRestoreNoisyDebugLines() {
        IConfigurationManager config = debugConfig(true, true, true);
        try (LogCapture ticks = LogCapture.attach(AImbientMusic.class);
                LogCapture gather = LogCapture.attach(MinecraftGameStateGatherer.class)) {
            ClientEvents.logDirectorTickIfEnabled(config, 1L, 0L, 1_000L);
            MinecraftGameStateGatherer.logGatherIfEnabled(config);
            MinecraftGameStateGatherer.logBiomeTagsIfNeeded(
                    config, Set.of("minecraft:is_plains"), Set.of());
            String captured = ticks.joined() + "\n" + gather.joined();
            assertTrue(captured.contains("Music System Tick #1"), captured);
            assertTrue(captured.contains("Gathering Minecraft raw game state"), captured);
            assertTrue(captured.contains("Found 1 biome tags"), captured);
        }
    }

    private static IConfigurationManager debugConfig(
            boolean enableLogging, boolean pipeline, boolean gathering) {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(enableLogging);
        when(config.getConfig(MusicConfigDefaults.Debug.LOG_PIPELINE_EXECUTION)).thenReturn(pipeline);
        when(config.getConfig(MusicConfigDefaults.Debug.LOG_CONTEXT_GATHERING)).thenReturn(gathering);
        return config;
    }
}
