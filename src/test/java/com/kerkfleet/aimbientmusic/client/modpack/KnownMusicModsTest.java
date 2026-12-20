package com.kerkfleet.aimbientmusic.client.modpack;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KnownMusicModsTest {

    @Test
    @DisplayName("Known ids are the modpack music mods and nothing else")
    void idsMatchTheModpackList() {
        assertEquals(java.util.List.of(
                "musictriggers",
                "musichud",
                "dynamicmusic",
                "ambientmusic",
                "musicplayer"), KnownMusicMods.IDS);
    }

    @Test
    @DisplayName("A loaded known mod is detected")
    void detectsALoadedMod() {
        assertTrue(KnownMusicMods.anyLoaded(modId -> "dynamicmusic".equals(modId)));
    }

    @Test
    @DisplayName("No known mod is loaded")
    void noneLoaded() {
        assertFalse(KnownMusicMods.anyLoaded(modId -> false));
    }

    @Test
    @DisplayName("A failed lookup does not crash and does not count as loaded")
    void probeFailureIsNotLoaded() {
        assertFalse(KnownMusicMods.anyLoaded(modId -> {
            throw new IllegalStateException("mod list unavailable");
        }));
    }

    @Test
    @DisplayName("One failed id does not hide another loaded music mod")
    void continuesAfterASingleFailure() {
        assertTrue(KnownMusicMods.anyLoaded(modId -> {
            if ("musictriggers".equals(modId)) {
                throw new IllegalStateException("boom");
            }
            return "musicplayer".equals(modId);
        }));
    }

    @Test
    @DisplayName("A null probe is treated as no music mod")
    void nullProbe() {
        assertFalse(KnownMusicMods.anyLoaded(null));
    }

    @Test
    @DisplayName("Forge mod list lookup does not throw when the game is not running")
    void forgeProbeIsSafeWithoutAGame() {
        ForgeModListProbe probe = new ForgeModListProbe();
        assertDoesNotThrow(() -> probe.isLoaded("musictriggers"));
        assertFalse(probe.isLoaded(null));
        assertFalse(probe.isLoaded(" "));
    }
}
