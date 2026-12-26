package com.kerkfleet.aimbientmusic.contract.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Spec 3 DW-4: canonical schemas and example payloads.
 */
class ContractFixtureTest {

    private static final Path CONTRACTS = Path.of("contracts/v1");
    private static final Path EXAMPLES = CONTRACTS.resolve("examples");
    private static final List<String> SCHEMAS = List.of(
            "context-fingerprint.schema.json",
            "catalog.schema.json",
            "account-status.schema.json",
            "generate-request.schema.json",
            "generate-response.schema.json",
            "error.schema.json");

    @Test
    @DisplayName("contracts/v1 contains the shared activity label list")
    void activityLabelsFileExistsAndParses() throws Exception {
        Path path = CONTRACTS.resolve("activity-labels.json");
        assertTrue(Files.isRegularFile(path), "missing activity-labels.json");
        Map<String, Object> table = ContractJson.asObject(
                ContractJson.parse(Files.readString(path, StandardCharsets.UTF_8)));
        assertEquals(1L, table.get("schema_version"));
        assertFalse(ContractJson.asArray(table.get("labels")).isEmpty());
        assertFalse(ContractJson.asArray(table.get("labels")).contains("combat"));
    }

    @Test
    @DisplayName("contracts/v1 contains the shared biome category table")
    void biomeCategoriesTableExistsAndParses() throws Exception {
        Path path = CONTRACTS.resolve("biome-categories.json");
        assertTrue(Files.isRegularFile(path), "missing biome-categories.json");
        Map<String, Object> table = ContractJson.asObject(
                ContractJson.parse(Files.readString(path, StandardCharsets.UTF_8)));
        Map<String, Object> exactIds = ContractJson.asObject(table.get("exact_ids"));
        assertEquals("FOREST", exactIds.get("taiga"));
        assertEquals("FROZEN", exactIds.get("grove"));
        assertEquals("FOREST", exactIds.get("cherry_grove"));
        assertEquals("WATER", exactIds.get("beach"));
        assertEquals("MOUNTAIN", exactIds.get("stony_shore"));
        assertFalse(ContractJson.asArray(table.get("token_fallbacks")).isEmpty());
        assertFalse(ContractJson.asArray(table.get("tag_fallbacks")).isEmpty());
    }

    @Test
    @DisplayName("contracts/v1 contains the six schemas")
    void sixSchemasExistAndParse() throws Exception {
        for (String name : SCHEMAS) {
            Path path = CONTRACTS.resolve(name);
            assertTrue(Files.isRegularFile(path), "missing schema " + name);
            Map<String, Object> schema = ContractJson.asObject(
                    ContractJson.parse(Files.readString(path, StandardCharsets.UTF_8)));
            assertEquals("object", schema.get("type"));
            assertNotNull(schema.get("properties"));
        }
        Map<String, Object> fingerprintSchema = ContractJson.asObject(
                ContractJson.parse(Files.readString(
                        CONTRACTS.resolve("context-fingerprint.schema.json"), StandardCharsets.UTF_8)));
        assertEquals(
                List.of(
                        "schema_version",
                        "dimension",
                        "biome",
                        "biome_tags",
                        "underground",
                        "time_of_day",
                        "weather",
                        "activity",
                        "in_combat",
                        "boss",
                        "structure_id"),
                ContractJson.asArray(fingerprintSchema.get("required")).stream()
                        .map(String::valueOf)
                        .toList());
        Map<String, Object> generateSchema = ContractJson.asObject(
                ContractJson.parse(Files.readString(
                        CONTRACTS.resolve("generate-request.schema.json"), StandardCharsets.UTF_8)));
        Map<String, Object> generateProperties = ContractJson.asObject(generateSchema.get("properties"));
        assertEquals(
                List.of("SHORT", "MEDIUM", "LONG", "EXTENDED"),
                ContractJson.asArray(ContractJson.asObject(generateProperties.get("length_bucket")).get("enum"))
                        .stream()
                        .map(String::valueOf)
                        .toList());
        Map<String, Object> properties = ContractJson.asObject(fingerprintSchema.get("properties"));
        assertEquals(1L, ContractJson.asObject(properties.get("schema_version")).get("const"));
        assertTrue(properties.containsKey("boss_entity_id"));
        assertTrue(properties.containsKey("environment"));
        assertTrue(properties.containsKey("biome_temperature"));
        assertTrue(properties.containsKey("biome_precipitation"));
        assertTrue(properties.containsKey("boss_bar_active"));
        assertTrue(properties.containsKey("high_altitude"));
        assertTrue(properties.containsKey("sheltered"));
        assertTrue(properties.containsKey("deep_underground"));
        assertTrue(properties.containsKey("near_settlement"));
        assertTrue(properties.containsKey("raid_active"));
        assertTrue(properties.containsKey("in_danger"));
        assertTrue(properties.containsKey("danger_reason"));
        assertTrue(properties.containsKey("moon_phase"));
    }

    @Test
    @DisplayName("every valid or degraded example parses and every invalid example is rejected")
    void examplesParseOrReject() throws Exception {
        try (Stream<Path> files = Files.list(EXAMPLES)) {
            List<Path> examples = files
                    .filter(path -> fileName(path).endsWith(".json"))
                    .sorted()
                    .toList();
            assertFalse(examples.isEmpty());
            for (Path example : examples) {
                String name = fileName(example);
                String json = Files.readString(example, StandardCharsets.UTF_8);
                if (name.contains(".invalid.")) {
                    assertThrows(ContractParseException.class, () -> parseByName(name, json), name);
                } else if (name.contains(".valid.") || name.contains(".degraded.")) {
                    assertNotNull(parseByName(name, json), name);
                } else {
                    throw new AssertionError("Example name must include valid, degraded, or invalid: " + name);
                }
            }
        }
    }

    @Test
    @DisplayName("unknown catalog tier degrades to library_pass")
    void unknownCatalogTierBecomesLibraryPass() throws Exception {
        CatalogV1 catalog = ContractV1Codec.parseCatalog(read("catalog.unknown-tier.degraded.json"));
        assertEquals(1, catalog.tracks().size());
        assertEquals(CatalogTier.LIBRARY_PASS, catalog.tracks().get(0).tier());
    }

    @Test
    @DisplayName("missing catalog tier stays unset")
    void missingCatalogTierStaysUnset() throws Exception {
        CatalogV1 catalog = ContractV1Codec.parseCatalog(read("catalog.missing-tier.degraded.json"));
        assertEquals(1, catalog.tracks().size());
        assertNull(catalog.tracks().get(0).tier());
    }

    @Test
    @DisplayName("unusable catalog entries are skipped")
    void unusableCatalogEntriesAreSkipped() throws Exception {
        CatalogV1 catalog = ContractV1Codec.parseCatalog(read("catalog.skip-unusable-entry.degraded.json"));
        assertEquals(1, catalog.tracks().size());
        assertEquals("free-0003", catalog.tracks().get(0).trackId());
    }

    @Test
    @DisplayName("unknown account tier degrades to FREE")
    void unknownAccountTierBecomesFree() throws Exception {
        AccountStatusV1 status = ContractV1Codec.parseAccountStatus(
                read("account-status.unknown-tier.degraded.json"));
        assertEquals(AccountTier.FREE, status.tier());
        assertEquals(3, status.creditsRemaining());
    }

    @Test
    @DisplayName("generate request fixtures contain no prompt text")
    void generateRequestFixturesContainNoPrompt() throws Exception {
        try (Stream<Path> files = Files.list(EXAMPLES)) {
            List<Path> requests = files
                    .filter(path -> fileName(path).startsWith("generate-request."))
                    .toList();
            assertFalse(requests.isEmpty());
            for (Path request : requests) {
                String json = Files.readString(request, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                assertFalse(json.contains("\"prompt\""), fileName(request));
            }
        }
        GenerateRequestV1 parsed = ContractV1Codec.parseGenerateRequest(
                read("generate-request.canonical.valid.json"));
        assertFalse(ContractV1Codec.writeGenerateRequest(parsed).contains("prompt"));
        GenerateRequestV1 extended = ContractV1Codec.parseGenerateRequest(
                read("generate-request.extended.valid.json"));
        assertEquals(
                com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket.EXTENDED,
                extended.lengthBucket());
        assertEquals("SHORT", ContractV1Codec.parseGenerateRequest(
                read("generate-request.canonical.valid.json")).lengthBucket().name());
        for (String bucket : List.of("SHORT", "MEDIUM", "LONG", "EXTENDED")) {
            String body = read("generate-request.canonical.valid.json")
                    .replace("\"SHORT\"", "\"" + bucket + "\"");
            assertEquals(bucket, ContractV1Codec.parseGenerateRequest(body).lengthBucket().name());
        }
    }

    @Test
    @DisplayName("fixtures use placeholder hosts only")
    void fixturesUsePlaceholderHosts() throws Exception {
        try (Stream<Path> files = Files.walk(CONTRACTS)) {
            List<Path> jsonFiles = files
                    .filter(path -> fileName(path).endsWith(".json"))
                    .toList();
            for (Path file : jsonFiles) {
                String text = Files.readString(file, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                assertFalse(text.contains("railway"), file.toString());
                assertFalse(text.contains("r2.cloudflarestorage"), file.toString());
            }
        }
    }

    private static Object parseByName(String name, String json) {
        if (name.startsWith("context-fingerprint.")) {
            return ContractV1Codec.parseContextFingerprint(json);
        }
        if (name.startsWith("catalog.")) {
            return ContractV1Codec.parseCatalog(json);
        }
        if (name.startsWith("account-status.")) {
            return ContractV1Codec.parseAccountStatus(json);
        }
        if (name.startsWith("generate-request.")) {
            return ContractV1Codec.parseGenerateRequest(json);
        }
        if (name.startsWith("generate-response.")) {
            return ContractV1Codec.parseGenerateResponse(json);
        }
        if (name.startsWith("error.")) {
            return ContractV1Codec.parseError(json);
        }
        throw new AssertionError("Unknown example kind: " + name);
    }

    private static String read(String name) throws Exception {
        return Files.readString(EXAMPLES.resolve(name), StandardCharsets.UTF_8);
    }

    private static String fileName(Path path) {
        Path name = path.getFileName();
        if (name == null) {
            throw new AssertionError("Path has no file name: " + path);
        }
        return name.toString();
    }
}
