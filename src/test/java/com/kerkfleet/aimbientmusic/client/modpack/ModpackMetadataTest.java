package com.kerkfleet.aimbientmusic.client.modpack;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ModpackMetadataTest {

    @Test
    @DisplayName("mods.toml stays on both sides and does not depend on music mods")
    void modsTomlHasNoMusicModDependency() throws Exception {
        String toml = Files.readString(Path.of("src/main/resources/META-INF/mods.toml"));

        assertTrue(toml.contains("side=\"BOTH\""));
        assertTrue(toml.contains("ordering=\"NONE\""));
        assertTrue(toml.contains("displayTest=\"IGNORE_ALL_VERSION\""));
        assertFalse(toml.contains("modId=\"musictriggers\""));
        assertFalse(toml.contains("modId=\"musichud\""));
        assertFalse(toml.contains("modId=\"dynamicmusic\""));
        assertFalse(toml.contains("modId=\"ambientmusic\""));
        assertFalse(toml.contains("modId=\"musicplayer\""));
        for (String modId : KnownMusicMods.IDS) {
            assertFalse(toml.contains("modId=\"" + modId + "\""));
        }
    }

    @Test
    @DisplayName("sounds.json does not name events whose ogg files are missing")
    void soundsJsonDoesNotRegisterMissingEvents() throws Exception {
        String sounds = Files.readString(Path.of("src/main/resources/assets/aimbientmusic/sounds.json"));

        assertFalse(sounds.contains("ambient_forest"));
        assertFalse(sounds.contains("ambient_cave"));
        assertFalse(sounds.contains("ambient_ocean"));
        assertFalse(sounds.contains("ambient_night"));
        assertFalse(sounds.contains(".ogg"));
    }

    @Test
    @DisplayName("Pack metadata stays on the 1.20.1 formats")
    void packFormats() throws Exception {
        String pack = Files.readString(Path.of("src/main/resources/pack.mcmeta"));

        assertTrue(pack.contains("\"pack_format\": 15"));
        assertTrue(pack.contains("\"forge:data_pack_format\": 12"));
    }
}
