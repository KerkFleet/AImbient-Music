package com.kerkfleet.aimbientmusic.client.input;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The in-world keybind still opens the status screen after the Pause button is removed.
 */
class StatusScreenKeybindRegressionTest {

    @Test
    @DisplayName("Existing keybind still opens the status screen in-world")
    void keybindStillOpensStatusScreenInWorld() throws Exception {
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        String lifecycle = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/shell/ClientModLifecycle.java"));
        String keys = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/input/AimbientKeyMappings.java"));
        String lang = Files.readString(Path.of(
                "src/main/resources/assets/aimbientmusic/lang/en_us.json"));

        assertTrue(lifecycle.contains("event.register(AimbientKeyMappings.OPEN_STATUS)"));
        assertTrue(keys.contains("key.aimbientmusic.open_status"));
        assertTrue(lang.contains("\"key.aimbientmusic.open_status\""));
        assertTrue(events.contains("openStatusScreenIfRequested(minecraft)"));
        assertTrue(events.contains("AimbientKeyMappings.OPEN_STATUS.consumeClick()"));
        assertTrue(events.contains("minecraft.screen == null"));
        assertTrue(events.contains("new AimbientStatusScreen(null)"));
        assertFalse(events.contains("onPauseScreenInit"));
    }
}
