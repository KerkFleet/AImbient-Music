package com.kerkfleet.aimbientmusic.contract.v1;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;

/**
 * Shared biome category table: file identity, ids, fallbacks, and missing data.
 */
class BiomeCategoriesContractTest {

    private static final Path BIOME_TABLE = Path.of("contracts/v1/biome-categories.json");
    private static final String HOSTED_SHA256 =
            "8baba487d5a38df33af80d500b85acac1c8a3e3c0183fb604b1f94b1b25fd166";

    private static final Map<String, BiomeCategory> RECONCILED = Map.of(
            "taiga", BiomeCategory.FOREST,
            "grove", BiomeCategory.FROZEN,
            "cherry_grove", BiomeCategory.FOREST,
            "beach", BiomeCategory.WATER,
            "stony_shore", BiomeCategory.MOUNTAIN);

    private static final List<TokenCase> TOKEN_CASES = List.of(
            new TokenCase("nether", "examplemod:crimson_woods", BiomeCategory.NETHER),
            new TokenCase("end", "examplemod:custom_end_realm", BiomeCategory.END),
            new TokenCase("underground", "examplemod:crystal_cave", BiomeCategory.UNDERGROUND),
            new TokenCase("jungle", "examplemod:crystal_jungle", BiomeCategory.JUNGLE),
            new TokenCase("jungle", "examplemod:bamboo_thicket", BiomeCategory.JUNGLE),
            new TokenCase("swamp", "examplemod:murky_swamp", BiomeCategory.SWAMP),
            new TokenCase("swamp", "examplemod:mangrove_delta", BiomeCategory.SWAMP),
            new TokenCase("savanna", "examplemod:dry_savanna", BiomeCategory.SAVANNA),
            new TokenCase("desert", "examplemod:red_desert", BiomeCategory.DESERT),
            new TokenCase("desert", "examplemod:clay_badlands", BiomeCategory.DESERT),
            new TokenCase("taiga", "examplemod:pine_taiga", BiomeCategory.FOREST),
            new TokenCase("grove", "examplemod:mystic_grove", BiomeCategory.FOREST),
            new TokenCase("beach", "examplemod:pebble_beach", BiomeCategory.WATER),
            new TokenCase("stony", "examplemod:stony_ridge", BiomeCategory.MOUNTAIN),
            new TokenCase("mountain", "examplemod:high_peak", BiomeCategory.MOUNTAIN),
            new TokenCase("water", "examplemod:hidden_ocean", BiomeCategory.WATER),
            new TokenCase("water", "examplemod:aquatic_depths", BiomeCategory.WATER),
            new TokenCase("forest", "twilightforest:twilight_forest", BiomeCategory.FOREST),
            new TokenCase("forest", "examplemod:silver_birch", BiomeCategory.FOREST),
            new TokenCase("forest", "examplemod:dark_oak_glen", BiomeCategory.FOREST),
            new TokenCase("forest", "examplemod:wooded_valley", BiomeCategory.FOREST),
            new TokenCase("plains", "examplemod:wide_plains", BiomeCategory.PLAINS),
            new TokenCase("plains", "examplemod:alpine_meadow", BiomeCategory.PLAINS),
            new TokenCase("plains", "examplemod:sunflower_fields", BiomeCategory.PLAINS),
            new TokenCase("frozen", "examplemod:frozen_waste", BiomeCategory.FROZEN));

    private static final List<TagCase> TAG_CASES = List.of(
            new TagCase("is_cave", "is_cave", BiomeCategory.UNDERGROUND),
            new TagCase("is_jungle", "is_jungle", BiomeCategory.JUNGLE),
            new TagCase("is_savanna", "is_savanna", BiomeCategory.SAVANNA),
            new TagCase("is_swamp", "is_swamp", BiomeCategory.SWAMP),
            new TagCase("is_taiga", "is_taiga", BiomeCategory.FOREST),
            new TagCase("is_mountain", "is_mountain", BiomeCategory.MOUNTAIN),
            new TagCase("is_beach", "is_beach", BiomeCategory.WATER),
            new TagCase("is_desert", "is_desert", BiomeCategory.DESERT),
            new TagCase("is_plains", "is_plains", BiomeCategory.PLAINS),
            new TagCase("is_frozen", "is_snowy", BiomeCategory.FROZEN),
            new TagCase("is_nether", "is_nether", BiomeCategory.NETHER),
            new TagCase("is_end", "is_end", BiomeCategory.END));

    @BeforeEach
    void reloadTable() {
        BiomeCategoryTable.reset();
    }

    @AfterEach
    void restoreTable() {
        BiomeCategoryTable.reset();
    }

    @Test
    @DisplayName("biome-categories.json is present and matches the hosted copy")
    void biomeCategoriesFileIsPresentAndByteIdentical() throws Exception {
        assertTrue(Files.isRegularFile(BIOME_TABLE), "missing contracts/v1/biome-categories.json");
        byte[] hosted = Files.readAllBytes(BIOME_TABLE);
        assertEquals(HOSTED_SHA256, sha256(hosted));
        try (InputStream in = BiomeCategoryTable.class.getResourceAsStream(
                BiomeCategoryTable.RESOURCE)) {
            assertTrue(in != null, "biome-categories.json missing from the runtime classpath");
            assertArrayEquals(hosted, in.readAllBytes());
        }
        Path processed = Path.of("build/resources/main/contracts/v1/biome-categories.json");
        if (Files.isRegularFile(processed)) {
            assertArrayEquals(hosted, Files.readAllBytes(processed));
        }
    }

    @Test
    @DisplayName("every listed id, including the five reconciled biomes, maps from the table")
    void everyListedIdIncludingReconciledBiomes() throws Exception {
        Map<String, Object> payload = loadContract();
        Map<String, Object> exactIds = ContractJson.asObject(payload.get("exact_ids"));
        assertTrue(!exactIds.isEmpty(), "exact_ids");
        for (Map.Entry<String, Object> entry : exactIds.entrySet()) {
            BiomeCategory expected = BiomeCategory.valueOf(String.valueOf(entry.getValue()));
            assertEquals(
                    expected,
                    BiomeCategoryTable.categoryOf("minecraft:" + entry.getKey(), Set.of()),
                    entry.getKey());
            assertEquals(
                    expected,
                    BiomeCategoryTable.categoryOf(entry.getKey(), Set.of("minecraft:is_ocean")),
                    entry.getKey() + " exact id wins over tags");
        }
        for (Map.Entry<String, BiomeCategory> entry : RECONCILED.entrySet()) {
            assertEquals(entry.getValue().name(), exactIds.get(entry.getKey()));
            assertEquals(entry.getValue(), BiomeCategoryTable.categoryOf(entry.getKey(), Set.of()));
        }
        assertEquals(BiomeCategory.FROZEN, BiomeCategoryTable.categoryOf("minecraft:snowy_taiga", Set.of()));
        assertEquals(BiomeCategory.FROZEN, BiomeCategoryTable.categoryOf("minecraft:snowy_beach", Set.of()));
    }

    @Test
    @DisplayName("every shared token and tag fallback rule maps as listed")
    void everySharedFallbackRule() throws Exception {
        Map<String, Object> payload = loadContract();
        List<Object> tokenFallbacks = ContractJson.asArray(payload.get("token_fallbacks"));
        List<Object> tagFallbacks = ContractJson.asArray(payload.get("tag_fallbacks"));
        Set<String> coveredTokenIds = TOKEN_CASES.stream()
                .map(TokenCase::ruleId)
                .collect(Collectors.toSet());
        for (Object raw : tokenFallbacks) {
            Map<String, Object> rule = ContractJson.asObject(raw);
            String ruleId = String.valueOf(rule.get("id"));
            if ("grove_exact".equals(ruleId)) {
                assertEquals(BiomeCategory.FROZEN, BiomeCategoryTable.categoryOf("grove", Set.of()));
                continue;
            }
            assertTrue(coveredTokenIds.contains(ruleId), "missing token case for " + ruleId);
        }
        for (TokenCase tokenCase : TOKEN_CASES) {
            assertEquals(
                    tokenCase.expected(),
                    BiomeCategoryTable.categoryOf(tokenCase.biomeId(), Set.of()),
                    tokenCase.biomeId());
        }

        Set<String> coveredTagIds = TAG_CASES.stream()
                .map(TagCase::ruleId)
                .collect(Collectors.toSet());
        for (Object raw : tagFallbacks) {
            Map<String, Object> rule = ContractJson.asObject(raw);
            String ruleId = String.valueOf(rule.get("id"));
            assertTrue(coveredTagIds.contains(ruleId), "missing tag case for " + ruleId);
        }
        for (TagCase tagCase : TAG_CASES) {
            assertEquals(
                    tagCase.expected(),
                    BiomeCategoryTable.categoryOf(
                            "examplemod:zzz", Set.of("minecraft:" + tagCase.tag())),
                    tagCase.tag());
        }

        assertEquals(
                BiomeCategory.FOREST,
                BiomeCategoryTable.categoryOf("examplemod:pine_taiga", Set.of("minecraft:is_ocean")));
        assertEquals(
                BiomeCategory.UNKNOWN,
                BiomeCategoryTable.categoryOf("examplemod:unknown_realm", Set.of()));
    }

    @Test
    @DisplayName("missing biome table uses the built-in copy and logs once")
    void missingFileUsesBuiltinCopyAndLogsOnce() {
        BiomeCategoryTable.useMissingForTests();
        try (LogCapture logs = LogCapture.attach(BiomeCategoryTable.class)) {
            assertEquals(BiomeCategory.WATER, BiomeCategoryTable.categoryOf("minecraft:beach", Set.of()));
            assertEquals(
                    BiomeCategory.MOUNTAIN,
                    BiomeCategoryTable.categoryOf("minecraft:stony_shore", Set.of()));
            assertEquals(BiomeCategory.FOREST, BiomeCategoryTable.categoryOf("minecraft:taiga", Set.of()));
            assertEquals(
                    BiomeCategory.FOREST,
                    BiomeCategoryTable.categoryOf("examplemod:pine_taiga", Set.of()));
            assertEquals(
                    BiomeCategory.WATER,
                    BiomeCategoryTable.categoryOf("examplemod:zzz", Set.of("minecraft:is_beach")));
            long warnings = logs.messages().stream()
                    .filter(line -> line.contains("built-in copy"))
                    .count();
            assertEquals(1, warnings);
        }
    }

    @Test
    @DisplayName("unreadable biome table uses the built-in copy and does not crash")
    void unreadableFileUsesBuiltinCopyWithoutCrash() {
        BiomeCategoryTable.useJsonForTests("{not-json");
        try (LogCapture logs = LogCapture.attach(BiomeCategoryTable.class)) {
            assertEquals(
                    BiomeCategory.FOREST,
                    BiomeCategoryTable.categoryOf("minecraft:cherry_grove", Set.of()));
            assertEquals(BiomeCategory.FROZEN, BiomeCategoryTable.categoryOf("minecraft:grove", Set.of()));
            assertEquals(
                    BiomeCategory.FOREST,
                    BiomeCategoryTable.categoryOf("examplemod:mystic_grove", Set.of()));
            long warnings = logs.messages().stream()
                    .filter(line -> line.contains("built-in copy"))
                    .count();
            assertEquals(1, warnings);
        }

        BiomeCategoryTable.useJsonForTests("{\"exact_ids\":[]}");
        assertEquals(BiomeCategory.WATER, BiomeCategoryTable.categoryOf("minecraft:beach", Set.of()));
    }

    private static Map<String, Object> loadContract() throws Exception {
        return ContractJson.asObject(
                ContractJson.parse(Files.readString(BIOME_TABLE, StandardCharsets.UTF_8)));
    }

    private static String sha256(byte[] bytes) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
        return HexFormat.of().formatHex(digest);
    }

    private record TokenCase(String ruleId, String biomeId, BiomeCategory expected) {
    }

    private record TagCase(String ruleId, String tag, BiomeCategory expected) {
    }
}
