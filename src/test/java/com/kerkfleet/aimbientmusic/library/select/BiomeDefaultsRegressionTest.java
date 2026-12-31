package com.kerkfleet.aimbientmusic.library.select;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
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
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.contract.v1.BiomeCategoryTable;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.CustomBiomeTagMapping;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Empty defaults and previous default tag lists keep built-in biome matching.
 */
class BiomeDefaultsRegressionTest {

    private static final Path BIOME_TABLE = Path.of("contracts/v1/biome-categories.json");
    private static final String HOSTED_SHA256 =
            "8baba487d5a38df33af80d500b85acac1c8a3e3c0183fb604b1f94b1b25fd166";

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
    @DisplayName("Empty defaults resolve every shared biome fixture as before")
    void emptyDefaultsKeepBuiltInResolution() throws Exception {
        loadConfig("");
        assertSharedFixturesUnchanged();
        assertExtraFixturesUnchanged();
    }

    @Test
    @DisplayName("Previous default tag lists resolve every shared biome fixture as before")
    void previousDefaultListsKeepBuiltInResolution() throws Exception {
        loadConfig(previousDefaultLists());
        assertSharedFixturesUnchanged();
        assertExtraFixturesUnchanged();
        CustomBiomeTags.load(configManager);
        assertSharedFixturesUnchanged();
        assertExtraFixturesUnchanged();
    }

    @Test
    @DisplayName("An added custom tag is kept and normalizing twice is stable")
    void addedCustomTagIsKeptAndNormalizeTwiceIsStable() throws Exception {
        loadConfig("""
                      forest_tags:
                        - "minecraft:is_forest"
                        - "forge:is_forest"
                        - "forge:is_coniferous"
                        - "forge:is_birch"
                        - "mymod:is_crystal"
                      plains_tags:
                        - "minecraft:is_plains"
                        - "forge:is_plains"
                        - "minecraft:is_meadow"
                        - "forge:is_meadow"
                        - "minecraft:is_sparse"
                """);
        ContextFingerprint custom = fingerprint("examplemod:zzz", Set.of("mymod:is_crystal"), false);
        assertEquals(BiomeCategory.FOREST, BiomeCategories.of(custom));
        List<String> first = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS);
        CustomBiomeTags.load(configManager);
        List<String> second = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS);
        assertEquals(first, second);
        assertEquals(List.of("mymod:is_crystal"), second);
        assertEquals(BiomeCategory.FOREST, BiomeCategories.of(custom));
    }

    @Test
    @DisplayName("contracts/v1/biome-categories.json is unchanged")
    void contractsStayUnchanged() throws Exception {
        byte[] bytes = Files.readAllBytes(BIOME_TABLE);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        assertEquals(HOSTED_SHA256, digest);
        try (var files = Files.walk(Path.of("contracts/v1"))) {
            assertTrue(files.anyMatch(path -> {
                Path name = path.getFileName();
                return name != null && "biome-categories.json".equals(name.toString());
            }));
        }
    }

    private void assertSharedFixturesUnchanged() throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(BIOME_TABLE, StandardCharsets.UTF_8))
                .getAsJsonObject();
        JsonObject exact = root.getAsJsonObject("exact_ids");
        for (Map.Entry<String, JsonElement> entry : exact.entrySet()) {
            String biomeId = "minecraft:" + entry.getKey();
            BiomeCategory expected = BiomeCategory.valueOf(entry.getValue().getAsString());
            assertEquals(expected, BiomeCategories.of(fingerprint(biomeId, Set.of(), false)), biomeId);
            assertEquals(expected, BiomeCategoryTable.categoryOf(biomeId, Set.of()), biomeId);
        }
        JsonArray tags = root.getAsJsonArray("tag_fallbacks");
        for (JsonElement element : tags) {
            JsonObject row = element.getAsJsonObject();
            BiomeCategory expected = BiomeCategory.valueOf(row.get("category").getAsString());
            for (JsonElement tag : row.getAsJsonArray("tags")) {
                String namespaced = "minecraft:" + tag.getAsString();
                ContextFingerprint fingerprint = fingerprint("examplemod:zzz", Set.of(namespaced), false);
                assertEquals(expected, BiomeCategories.of(fingerprint), namespaced);
            }
        }
    }

    private void assertExtraFixturesUnchanged() {
        assertEquals(BiomeCategory.UNKNOWN,
                BiomeCategories.of(fingerprint("examplemod:mystery", Set.of(), false)));
        assertEquals(BiomeCategory.NETHER, BiomeCategories.of(new ContextFingerprint(
                "minecraft:the_nether", "minecraft:nether_wastes", Set.of(), false,
                "day", "clear", "exploring", false, false, null)));
        assertEquals(BiomeCategory.END, BiomeCategories.of(new ContextFingerprint(
                "minecraft:the_end", "minecraft:the_end", Set.of(), false,
                "day", "clear", "exploring", false, false, null)));
        assertEquals(BiomeCategory.UNDERGROUND,
                BiomeCategories.of(fingerprint("examplemod:zzz", Set.of(), true)));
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

    private static ContextFingerprint fingerprint(String biomeId, Set<String> tags, boolean underground) {
        return new ContextFingerprint(
                "minecraft:overworld",
                biomeId,
                tags,
                underground,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = BiomeDefaultsRegressionTest.class
                .getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }
}
