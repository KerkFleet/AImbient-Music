package com.kerkfleet.aimbientmusic.client.events;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Live Music-slider mute must be read in {@code ClientEvents} and passed into
 * the shell. The 7-arg {@code acceptClientTick} overload defaults mute to false.
 */
class ClientEventsMuteWiringTest {

    @Test
    @DisplayName("ClientEvents reads the Music slider and passes mute into the shell tick")
    void musicSliderMuteIsReadAndPassedThrough() throws Exception {
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));

        assertTrue(events.contains("readMusicMuted()"));
        assertTrue(events.contains("MinecraftVolumeSource"));
        assertTrue(events.contains("new MinecraftVolumeSource().music() <= 0.0f"));

        int tickAt = events.indexOf("public static void onClientTick");
        int playAt = events.indexOf("public static void onPlaySound");
        assertTrue(tickAt >= 0);
        assertTrue(playAt > tickAt);
        String tickHandler = events.substring(tickAt, playAt);
        int acceptAt = tickHandler.indexOf("acceptClientTick(");
        assertTrue(acceptAt >= 0);
        String acceptCall = tickHandler.substring(acceptAt);
        assertTrue(acceptCall.contains("readMusicMuted()"));
        assertTrue(acceptCall.indexOf("readMusicMuted()") < acceptCall.indexOf("VanillaMusicSilencer.INSTANCE"));
    }

    @Test
    @DisplayName("PlaySoundEvent handler consults ownership and the suppression policy before cancel")
    void playSoundHandlerUsesOwnershipAndPolicy() throws Exception {
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        int handlerAt = events.indexOf("public static void onPlaySound");
        int nextAt = events.indexOf("public static void onLoggingOut");
        assertTrue(handlerAt >= 0);
        assertTrue(nextAt > handlerAt);
        String handler = events.substring(handlerAt, nextAt);

        int ownsAt = handler.indexOf("ownsMusic()");
        int policyAt = handler.indexOf("VanillaMusicSuppressionPolicy.shouldCancel");
        int cancelAt = handler.indexOf("setSound(null)");
        assertTrue(ownsAt >= 0);
        assertTrue(policyAt > ownsAt);
        assertTrue(cancelAt > policyAt);
        assertTrue(handler.contains("shouldCancel(location.toString(), sourceName, ownsMusic)"));
    }
}
