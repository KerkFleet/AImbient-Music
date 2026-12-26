package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Client-safe LOS decisions and gatherer wiring.
 */
class ClientHostileLosTest {

    @Test
    @DisplayName("A miss is a clear line of sight")
    void missIsClear() {
        assertTrue(ClientHostileLos.isClear(true, 0.0, 8.0));
    }

    @Test
    @DisplayName("A solid block hit before the target blocks line of sight")
    void solidBlockBeforeTargetBlocksSight() {
        assertFalse(ClientHostileLos.isClear(false, 4.0, 10.0));
    }

    @Test
    @DisplayName("A clip that reaches the target stays visible")
    void clipReachingTargetStaysVisible() {
        assertTrue(ClientHostileLos.isClear(false, 10.0, 10.0));
    }

    @Test
    @DisplayName("Gatherer uses client-safe Level.clip and Enemy checks")
    void gathererUsesClientSafeClipAndEnemyCheck() throws Exception {
        String gatherer = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/MinecraftGameStateGatherer.java"));
        String los = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gather/ClientHostileLos.java"));

        assertTrue(gatherer.contains("mob instanceof Enemy"));
        assertTrue(gatherer.contains("ClientHostileLos.hasLineOfSight"));
        assertTrue(los.contains(".clip("));
        assertTrue(los.contains("ClipContext.Block.COLLIDER"));
        assertFalse(los.contains("net.minecraft.server"));
        assertFalse(los.contains("net.minecraft.client"));
        assertFalse(gatherer.contains(".getTarget("));
    }
}
