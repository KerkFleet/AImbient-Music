package com.kerkfleet.aimbientmusic.library.select;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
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
import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.CustomBiomeTagMapping;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Custom biome tag lists map extra tags before the built-in table.
 */
class CustomBiomeTagsTest {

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
    @DisplayName("Each custom tag list maps context and candidate category")
    void eachListMapsContextCandidateAndPrompt(
            String listKey, BiomeCategory category, String contextTag, String candidateTag)
            throws IOException {
        loadLists(listKey + ":\n        - \"" + contextTag + "\"\n        - \"" + candidateTag + "\"");

        ContextFingerprint context = fingerprint("examplemod:alpha_crystal", Set.of(contextTag));
        ContextFingerprint candidate = fingerprint("examplemod:beta_crystal", Set.of(candidateTag));
        assertEquals(category, BiomeCategories.of(context));
        assertEquals(category, BiomeCategories.of(candidate));

        TrackSelector selector = new TrackSelector(new Random(14L));
        TrackRequest request = SelectorFixtures.ambient(context, TrackLengthBucket.MEDIUM);
        LibraryTrack track = SelectorFixtures.track("custom", candidate, TrackLengthBucket.MEDIUM);
        assertEquals(3, selector.rungOf(request, track));
        assertEquals("custom", selector.select(request, List.of(track), new RecencyHistory()).orElseThrow().id());
    }

    @Test
    @DisplayName("A leading hash and mixed case still match the namespaced tag")
    void hashPrefixAndCaseMatch() throws IOException {
        loadLists("forest_tags:\n        - \"#MyMod:Is_Crystal\"");
        ContextFingerprint biome = fingerprint("examplemod:zzz", Set.of("mymod:is_crystal"));
        assertEquals(BiomeCategory.FOREST, BiomeCategories.of(biome));
    }

    @Test
    @DisplayName("A custom tag overrides a built-in category")
    void customTagOverridesBuiltInCategory() throws IOException {
        loadLists("desert_tags:\n        - \"minecraft:is_forest\"");
        ContextFingerprint forest = fingerprint("minecraft:forest", Set.of("minecraft:is_forest"));
        assertEquals(BiomeCategory.DESERT, BiomeCategories.of(forest));
    }

    @Test
    @DisplayName("Conflicting custom lists use cave before forest")
    void conflictingListsUsePriorityOrder() throws IOException {
        loadLists("""
                cave_tags:
                        - "mymod:shared"
                      forest_tags:
                        - "mymod:shared"
                """);
        ContextFingerprint biome = fingerprint("examplemod:zzz", Set.of("mymod:shared"));
        assertEquals(BiomeCategory.UNDERGROUND, BiomeCategories.of(biome));
    }

    @Test
    @DisplayName("Invalid custom tag entries are skipped with one WARN")
    void invalidEntriesAreSkippedWithOneWarn() throws IOException {
        try (LogCapture logs = LogCapture.attach(CustomBiomeTags.class)) {
            loadLists("""
                    forest_tags:
                            - "mymod:is_crystal"
                            - "not-a-tag"
                            - 12
                    """);
            assertEquals(1, logs.warnCount(), logs.joined());
            assertTrue(logs.joined().contains("Skipped invalid biome_categorization custom tag entries"));
        }
        ContextFingerprint kept = fingerprint("examplemod:zzz", Set.of("mymod:is_crystal"));
        assertEquals(BiomeCategory.FOREST, BiomeCategories.of(kept));
        ContextFingerprint skipped = fingerprint("examplemod:zzz", Set.of("not-a-tag"));
        assertEquals(BiomeCategory.UNKNOWN, BiomeCategories.of(skipped));
    }

    static Stream<Arguments> tagLists() {
        return Stream.of(
                Arguments.of("cave_tags", BiomeCategory.UNDERGROUND, "mymod:cave_a", "mymod:cave_b"),
                Arguments.of("savanna_tags", BiomeCategory.SAVANNA, "mymod:savanna_a", "mymod:savanna_b"),
                Arguments.of("jungle_tags", BiomeCategory.JUNGLE, "mymod:jungle_a", "mymod:jungle_b"),
                Arguments.of("swamp_tags", BiomeCategory.SWAMP, "mymod:swamp_a", "mymod:swamp_b"),
                Arguments.of("forest_tags", BiomeCategory.FOREST, "mymod:forest_a", "mymod:forest_b"),
                Arguments.of("mountain_tags", BiomeCategory.MOUNTAIN, "mymod:mountain_a", "mymod:mountain_b"),
                Arguments.of("desert_tags", BiomeCategory.DESERT, "mymod:desert_a", "mymod:desert_b"),
                Arguments.of("frozen_tags", BiomeCategory.FROZEN, "mymod:frozen_a", "mymod:frozen_b"),
                Arguments.of("water_tags", BiomeCategory.WATER, "mymod:water_a", "mymod:water_b"),
                Arguments.of("plains_tags", BiomeCategory.PLAINS, "mymod:plains_a", "mymod:plains_b"));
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

    private static ContextFingerprint fingerprint(String biomeId, Set<String> tags) {
        return new ContextFingerprint(
                "minecraft:overworld",
                biomeId,
                tags,
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = CustomBiomeTagsTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }
}
