package com.kerkfleet.aimbientmusic.client.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ClientRegistrationTest {

    @Test
    @DisplayName("ClientEvents is registered once, from client setup")
    void oneRegistration() throws Exception {
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        String mod = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/AImbientMusic.java"));
        String lifecycle = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/shell/ClientModLifecycle.java"));

        assertFalse(events.contains("EventBusSubscriber"));
        assertFalse(mod.contains("EVENT_BUS.register(ClientEvents"));
        assertEquals(1, count(lifecycle, "EVENT_BUS.register(ClientEvents.class)"));
        assertTrue(events.contains("LoggingOut"));
        assertTrue(events.contains("LevelEvent.Unload"));
        assertTrue(events.contains("PlaySoundEvent"));
        assertTrue(events.contains("setSound(null)"));
        String silencer = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/audio/VanillaMusicSilencer.java"));
        assertTrue(silencer.contains("stopPlaying()"));
        assertFalse(silencer.contains("SoundSource.MUSIC"));
    }

    private static int count(String text, String needle) {
        int found = 0;
        int from = 0;
        while (true) {
            int next = text.indexOf(needle, from);
            if (next < 0) {
                return found;
            }
            found++;
            from = next + needle.length();
        }
    }
}
