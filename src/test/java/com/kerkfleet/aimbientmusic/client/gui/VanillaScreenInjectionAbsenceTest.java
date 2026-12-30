package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * No AImbient button is injected into vanilla Pause, Title, or Options screens.
 */
class VanillaScreenInjectionAbsenceTest {

    @Test
    @DisplayName("Client code does not inject a button into PauseScreen, TitleScreen, or OptionsScreen")
    void noVanillaMenuButtonInjection() throws Exception {
        Path clientRoot = Path.of("src/main/java/com/kerkfleet/aimbientmusic/client");
        try (Stream<Path> files = Files.walk(clientRoot)) {
            files.filter(path -> path.toString().endsWith(".java")).forEach(this::assertNoInjection);
        }

        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        assertFalse(events.contains("onPauseScreenInit"));
        assertFalse(events.contains("PauseScreen"));
        assertFalse(events.contains("TitleScreen"));
        assertFalse(events.contains("OptionsScreen"));
        assertFalse(events.contains("ScreenEvent"));
        assertTrue(events.contains("openStatusScreenIfRequested"));
    }

    private void assertNoInjection(Path path) {
        try {
            String source = Files.readString(path);
            assertFalse(source.contains("onPauseScreenInit"), path + " still injects a pause button");
            assertFalse(source.contains("PauseScreen"), path + " still names PauseScreen");
            assertFalse(source.contains("TitleScreen"), path + " still names TitleScreen");
            assertFalse(source.contains("OptionsScreen"), path + " still names OptionsScreen");
            assertFalse(source.contains("ScreenEvent.Init"), path + " still listens for screen init");
        } catch (IOException failure) {
            throw new AssertionError("Could not read " + path, failure);
        }
    }
}
