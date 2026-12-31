package com.kerkfleet.aimbientmusic.prompt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kerkfleet.aimbientmusic.configuration.CustomBiomeTags;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.contract.v1.BiomeCategoryTable;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.CustomBiomeTagMapping;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Empty defaults and previous default tag lists keep prompt biome matching.
 */
class PromptBiomeDefaultsRegressionTest {

    private static final Path BIOME_TABLE = Path.of("contracts/v1/biome-categories.json");

    @TempDir
    Path tempDir;

    private YamlConfigurationManager configManager;

    @BeforeEach
    void reset() {
        BiomeCategoryTable.reset();
        CustomBiomeTagMapping.reset();
    }

    @AfterEach
    void tearDown() {
        BiomeCategoryTable.reset();
        CustomBiomeTagMapping.reset();
        if (configManager != null) {
            configManager.shutdown();
        }
    }

    @Test
    @DisplayName("Empty defaults resolve every shared biome fixture for prompts")
    void emptyDefaultsKeepPromptResolution() throws Exception {
        loadConfig("");
        assertSharedFixturesUnchanged();
    }

    @Test
    @DisplayName("Previous default tag lists resolve every shared biome fixture for prompts")
    void previousDefaultListsKeepPromptResolution() throws Exception {
        loadConfig(previousDefaultLists());
        assertSharedFixturesUnchanged();
        CustomBiomeTags.load(configManager);
        assertSharedFixturesUnchanged();
    }

    @Test
    @DisplayName("An added custom tag remaps the prompt category")
    void addedCustomTagRemapsPromptCategory() throws Exception {
        loadConfig("""
                      forest_tags:
                        - "mymod:is_crystal"
                """);
        assertEquals(
                BiomeCategory.FOREST,
                PromptVocabulary.categoryOf("examplemod:zzz", Set.of("mymod:is_crystal")));
    }

    private void assertSharedFixturesUnchanged() throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(BIOME_TABLE, StandardCharsets.UTF_8))
                .getAsJsonObject();
        JsonObject exact = root.getAsJsonObject("exact_ids");
        for (Map.Entry<String, JsonElement> entry : exact.entrySet()) {
            String biomeId = "minecraft:" + entry.getKey();
            BiomeCategory expected = BiomeCategory.valueOf(entry.getValue().getAsString());
            assertEquals(expected, PromptVocabulary.categoryOf(biomeId, Set.of()), biomeId);
        }
        JsonArray tags = root.getAsJsonArray("tag_fallbacks");
        for (JsonElement element : tags) {
            JsonObject row = element.getAsJsonObject();
            BiomeCategory expected = BiomeCategory.valueOf(row.get("category").getAsString());
            for (JsonElement tag : row.getAsJsonArray("tags")) {
                String namespaced = "minecraft:" + tag.getAsString();
                assertEquals(
                        expected,
                        PromptVocabulary.categoryOf("examplemod:zzz", Set.of(namespaced)),
                        namespaced);
            }
        }
    }

    private void loadConfig(String biomeYaml) throws IOException {
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        Path configFile = tempDir.resolve("aimbient-music.yml");
        copyBundledDefaults(defaultsFile);
        String body = biomeYaml == null || biomeYaml.isBlank()
                ? """
                music_system:
                  player_settings:
                    enabled: true
                """
                : """
                music_system:
                  algorithm:
                    biome_categorization:
                %s
                """.formatted(biomeYaml);
        Files.writeString(configFile, body);
        if (configManager != null) {
            configManager.shutdown();
        }
        configManager = new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
        CustomBiomeTags.load(configManager);
    }

    private static String previousDefaultLists() {
        return """
                      forest_tags:
                        - "minecraft:is_forest"
                        - "forge:is_forest"
                        - "forge:is_coniferous"
                        - "forge:is_birch"
                      plains_tags:
                        - "minecraft:is_plains"
                        - "forge:is_plains"
                        - "minecraft:is_meadow"
                        - "forge:is_meadow"
                        - "minecraft:is_sparse"
                      mountain_tags:
                        - "minecraft:is_mountain"
                        - "forge:is_mountain"
                        - "minecraft:is_peak"
                        - "forge:is_peak"
                        - "minecraft:is_windswept"
                        - "forge:is_windswept"
                      desert_tags:
                        - "minecraft:is_desert"
                        - "forge:is_desert"
                        - "forge:is_dry"
                        - "forge:is_hot"
                        - "minecraft:is_badlands"
                        - "forge:is_badlands"
                      jungle_tags:
                        - "minecraft:is_jungle"
                        - "forge:is_jungle"
                        - "forge:is_dense"
                        - "forge:is_lush"
                      savanna_tags:
                        - "minecraft:is_savanna"
                        - "forge:is_savanna"
                      water_tags:
                        - "minecraft:is_ocean"
                        - "minecraft:is_deep_ocean"
                        - "minecraft:is_river"
                        - "forge:is_water"
                        - "forge:is_wet"
                      frozen_tags:
                        - "minecraft:is_taiga"
                        - "minecraft:is_snowy"
                        - "forge:is_cold"
                        - "forge:is_snowy"
                        - "minecraft:is_frozen"
                        - "forge:is_frozen"
                      swamp_tags:
                        - "minecraft:is_swamp"
                        - "forge:is_swamp"
                        - "forge:is_wet"
                        - "forge:is_magical"
                      cave_tags:
                        - "forge:is_cave"
                """;
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = PromptBiomeDefaultsRegressionTest.class
                .getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }
}
