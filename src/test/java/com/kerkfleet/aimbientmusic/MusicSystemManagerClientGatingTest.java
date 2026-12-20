package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Common music-system wiring must not name client Minecraft classes.
 */
class MusicSystemManagerClientGatingTest {

    @Test
    @DisplayName("MusicSystemManager does not import client Minecraft or client-package classes")
    void managerDoesNotImportClientClasses() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/MusicSystemManager.java"));
        assertFalse(source.contains("import net.minecraft.client"));
        assertFalse(source.contains("import com.kerkfleet.aimbientmusic.client"));
        assertTrue(source.contains("MusicDirector"));
        assertTrue(source.contains("NoGeneration"));
        assertTrue(source.contains("onTick(ContextSnapshot"));
    }

    @Test
    @DisplayName("Client setup starts the manager on the client path only")
    void clientSetupStartsManagerOnClientPath() throws Exception {
        String lifecycle = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/shell/ClientModLifecycle.java"));
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        assertTrue(lifecycle.contains("MusicSystemManager.getInstance()"));
        assertTrue(lifecycle.contains("ClientAudioPlaybackFactory::create"));
        assertTrue(lifecycle.contains("EVENT_BUS.register(ClientEvents.class)"));
        assertTrue(events.contains("ClientContextAdapter"));
        assertTrue(events.contains("applyDirectorTick"));
        assertFalse(events.contains("onGameTick"));
        assertFalse(events.contains("MusicAlgorithmPipeline"));
    }
}
