package com.kerkfleet.aimbientmusic.prompt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.kerkfleet.aimbientmusic.configuration.CustomBiomeTags;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.CustomBiomeTagMapping;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Prompt wording uses the same custom biome-tag mapping as track selection.
 */
class CustomBiomePromptTest {

    @TempDir
    Path tempDir;

    private YamlConfigurationManager configManager;

    @BeforeEach
    void resetMapping() {
        CustomBiomeTagMapping.reset();
    }

    @AfterEach
    void tearDown() {
        CustomBiomeTagMapping.reset();
        if (configManager != null) {
            configManager.shutdown();
        }
    }

    @ParameterizedTest
    @MethodSource("tagLists")
    @DisplayName("Each custom tag list maps the prompt category")
    void eachListMapsPromptCategory(String listKey, BiomeCategory category, String tag)
            throws IOException {
        loadLists(listKey + ":\n        - \"" + tag + "\"");
        assertEquals(category, PromptVocabulary.categoryOf("examplemod:alpha_crystal", Set.of(tag)));
    }

    @Test
    @DisplayName("A leading hash and mixed case still match the prompt category")
    void hashPrefixAndCaseMatch() throws IOException {
        loadLists("forest_tags:\n        - \"#MyMod:Is_Crystal\"");
        assertEquals(
                BiomeCategory.FOREST,
                PromptVocabulary.categoryOf("examplemod:zzz", Set.of("mymod:is_crystal")));
    }

    @Test
    @DisplayName("A custom tag overrides a built-in prompt category")
    void customTagOverridesBuiltInCategory() throws IOException {
        loadLists("desert_tags:\n        - \"minecraft:is_forest\"");
        assertEquals(
                BiomeCategory.DESERT,
                PromptVocabulary.categoryOf("minecraft:forest", Set.of("minecraft:is_forest")));
    }

    @Test
    @DisplayName("Conflicting custom lists use cave before forest in prompts")
    void conflictingListsUsePriorityOrder() throws IOException {
        loadLists("""
                cave_tags:
                        - "mymod:shared"
                      forest_tags:
                        - "mymod:shared"
                """);
        assertEquals(
                BiomeCategory.UNDERGROUND,
                PromptVocabulary.categoryOf("examplemod:zzz", Set.of("mymod:shared")));
    }

    static Stream<Arguments> tagLists() {
        return Stream.of(
                Arguments.of("cave_tags", BiomeCategory.UNDERGROUND, "mymod:cave_a"),
                Arguments.of("savanna_tags", BiomeCategory.SAVANNA, "mymod:savanna_a"),
                Arguments.of("jungle_tags", BiomeCategory.JUNGLE, "mymod:jungle_a"),
                Arguments.of("swamp_tags", BiomeCategory.SWAMP, "mymod:swamp_a"),
                Arguments.of("forest_tags", BiomeCategory.FOREST, "mymod:forest_a"),
                Arguments.of("mountain_tags", BiomeCategory.MOUNTAIN, "mymod:mountain_a"),
                Arguments.of("desert_tags", BiomeCategory.DESERT, "mymod:desert_a"),
                Arguments.of("frozen_tags", BiomeCategory.FROZEN, "mymod:frozen_a"),
                Arguments.of("water_tags", BiomeCategory.WATER, "mymod:water_a"),
                Arguments.of("plains_tags", BiomeCategory.PLAINS, "mymod:plains_a"));
    }

    private void loadLists(String listsYaml) throws IOException {
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        Path configFile = tempDir.resolve("aimbient-music.yml");
        copyBundledDefaults(defaultsFile);
        Files.writeString(configFile, """
                music_system:
                  algorithm:
                    biome_categorization:
                      %s
                """.formatted(listsYaml));
        if (configManager != null) {
            configManager.shutdown();
        }
        configManager = new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
        CustomBiomeTags.load(configManager);
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = CustomBiomePromptTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }
}
