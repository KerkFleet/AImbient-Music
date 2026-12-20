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
        assertTrue(source.contains("installGameStateGathererFactory"));
        assertTrue(source.contains("IGameStateGathererFactory"));
        assertTrue(Files.isRegularFile(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/IGameStateGathererFactory.java")));
    }

    @Test
    @DisplayName("Client setup installs the Minecraft gatherer factory before starting the manager")
    void clientSetupInstallsGathererFactory() throws Exception {
        String lifecycle = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/shell/ClientModLifecycle.java"));
        assertTrue(lifecycle.contains("installGameStateGathererFactory"));
        assertTrue(lifecycle.contains("MinecraftGameStateGatherer"));
        assertTrue(lifecycle.contains("Minecraft.getInstance()"));
        int installAt = lifecycle.indexOf("installGameStateGathererFactory");
        int startAt = lifecycle.indexOf("MusicSystemManager.getInstance()");
        assertTrue(installAt >= 0 && startAt > installAt);
    }
}
