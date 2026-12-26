package com.kerkfleet.aimbientmusic.contract.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Spec 3 DW-3: ContextFingerprint v1 snake_case contract.
 */
class ContextFingerprintV1ContractTest {

    private static final Path EXAMPLES = Path.of("contracts/v1/examples");

    @Test
    @DisplayName("canonical fingerprint serializes to the exact v1 snake_case payload")
    void canonicalFingerprintMatchesFixture() throws Exception {
        String fixture = read("context-fingerprint.canonical.valid.json");
        ContextFingerprintV1 parsed = ContractV1Codec.parseContextFingerprint(fixture);
        Map<String, Object> expected = ContractJson.asObject(ContractJson.parse(fixture));
        Map<String, Object> actual = ContractJson.asObject(
                ContractJson.parse(ContractV1Codec.writeContextFingerprint(parsed)));

        assertEquals(expected, actual);
        assertEquals("minecraft:cherry_grove", actual.get("biome"));
        assertEquals(Boolean.FALSE, actual.get("in_combat"));
        assertEquals(Boolean.FALSE, actual.get("boss"));
        assertTrue(actual.containsKey("structure_id"));
        assertNull(actual.get("structure_id"));
        assertFalse(actual.containsKey("biomeId"));
        assertFalse(actual.containsKey("inCombat"));
        assertFalse(actual.containsKey("nearBoss"));
    }

    @Test
    @DisplayName("fingerprint round-trips through the domain record")
    void fingerprintRoundTripsThroughDomain() throws Exception {
        ContextFingerprintV1 parsed = ContractV1Codec.parseContextFingerprint(
                read("context-fingerprint.canonical.valid.json"));
        ContextFingerprint domain = parsed.toDomain();
        ContextFingerprintV1 again = ContextFingerprintV1.fromDomain(domain);

        assertEquals("minecraft:overworld", domain.dimension());
        assertEquals("minecraft:cherry_grove", domain.biomeId());
        assertEquals(Set.of("minecraft:is_overworld", "aimbientmusic:forest"), domain.biomeTags());
        assertFalse(domain.inCombat());
        assertFalse(domain.nearBoss());
        assertNull(domain.structureId());
        assertEquals(parsed.dimension(), again.dimension());
        assertEquals(parsed.biome(), again.biome());
        assertEquals(Set.copyOf(parsed.biomeTags()), Set.copyOf(again.biomeTags()));
        assertNull(again.structureId());
    }

    @Test
    @DisplayName("structure_id null is preserved on serialize")
    void structureIdNullIsPreserved() {
        ContextFingerprint domain = new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
        String json = ContractV1Codec.writeContextFingerprint(ContextFingerprintV1.fromDomain(domain));
        Map<String, Object> payload = ContractJson.asObject(ContractJson.parse(json));

        assertTrue(json.contains("\"structure_id\": null"));
        assertTrue(payload.containsKey("structure_id"));
        assertNull(payload.get("structure_id"));
        assertNull(ContractV1Codec.parseContextFingerprint(json).structureId());
    }

    @Test
    @DisplayName("unknown fingerprint fields are ignored")
    void unknownFieldsAreIgnored() throws Exception {
        ContextFingerprintV1 parsed = ContractV1Codec.parseContextFingerprint(
                read("context-fingerprint.unknown-fields.valid.json"));
        ContextFingerprintV1 canonical = ContractV1Codec.parseContextFingerprint(
                read("context-fingerprint.canonical.valid.json"));

        assertEquals(canonical.dimension(), parsed.dimension());
        assertEquals(canonical.biome(), parsed.biome());
        assertEquals(canonical.biomeTags(), parsed.biomeTags());
        assertEquals(canonical.toDomain(), parsed.toDomain());
        String written = ContractV1Codec.writeContextFingerprint(parsed);
        assertFalse(written.contains("future_field"));
        assertFalse(written.contains("nested_extra"));
    }

    @Test
    @DisplayName("fingerprint plus bucket and loop serialize to the generate-request payload")
    void fingerprintBucketAndLoopMatchGenerateRequest() throws Exception {
        String fixture = read("generate-request.canonical.valid.json");
        ContextFingerprintV1 fingerprint = ContractV1Codec.parseContextFingerprint(
                read("context-fingerprint.canonical.valid.json"));
        TrackRequest request = new TrackRequest(
                fingerprint.toDomain(), TrackLengthBucket.SHORT, PlaybackPriority.AMBIENT, true);
        GenerateRequestV1 encoded = GenerateRequestV1.of(
                request.context(), request.lengthBucket(), request.loop());
        Map<String, Object> actual = ContractJson.asObject(
                ContractJson.parse(ContractV1Codec.writeGenerateRequest(encoded)));
        Map<String, Object> expected = ContractJson.asObject(ContractJson.parse(fixture));

        assertEquals(1L, actual.get("schema_version"));
        assertEquals("SHORT", actual.get("length_bucket"));
        assertEquals(Boolean.TRUE, actual.get("loopable"));
        assertEquals(expected.get("length_bucket"), actual.get("length_bucket"));
        assertEquals(expected.get("loopable"), actual.get("loopable"));
        Map<String, Object> actualFingerprint = ContractJson.asObject(actual.get("fingerprint"));
        Map<String, Object> expectedFingerprint = ContractJson.asObject(expected.get("fingerprint"));
        assertEquals(expectedFingerprint.get("biome"), actualFingerprint.get("biome"));
        assertEquals(expectedFingerprint.get("in_combat"), actualFingerprint.get("in_combat"));
        assertEquals(expectedFingerprint.get("boss"), actualFingerprint.get("boss"));
        assertNull(actualFingerprint.get("structure_id"));
        assertEquals(
                Set.copyOf(ContractJson.asArray(expectedFingerprint.get("biome_tags")).stream()
                        .map(String::valueOf)
                        .toList()),
                Set.copyOf(ContractJson.asArray(actualFingerprint.get("biome_tags")).stream()
                        .map(String::valueOf)
                        .toList()));

        GenerateRequestV1 roundTrip = ContractV1Codec.parseGenerateRequest(
                ContractV1Codec.writeGenerateRequest(encoded));
        assertEquals(encoded.lengthBucket(), roundTrip.lengthBucket());
        assertEquals(encoded.loopable(), roundTrip.loopable());
        assertEquals(encoded.fingerprint().toDomain(), roundTrip.fingerprint().toDomain());
        assertFalse(ContractV1Codec.writeGenerateRequest(encoded).contains("prompt"));
    }

    @Test
    @DisplayName("unknown time_of_day and weather degrade to empty strings")
    void unknownEnumsDegradeToNeutral() throws Exception {
        ContextFingerprintV1 parsed = ContractV1Codec.parseContextFingerprint(
                read("context-fingerprint.unknown-enums.degraded.json"));
        assertEquals("", parsed.timeOfDay());
        assertEquals("", parsed.weather());
        assertEquals("exploring", parsed.activity());
        assertEquals(List.of(), parsed.biomeTags());
        assertEquals("", parsed.bossEntityId());
        assertEquals("SURFACE", parsed.environment());
        assertEquals(null, parsed.biomeTemperature());
        assertEquals("", parsed.biomePrecipitation());
        assertFalse(parsed.bossBarActive());
        assertFalse(parsed.highAltitude());
        assertFalse(parsed.sheltered());
        assertFalse(parsed.deepUnderground());
    }

    @Test
    @DisplayName("canonical fingerprint without optional fields takes spec defaults")
    void canonicalFingerprintTakesOptionalDefaults() throws Exception {
        ContextFingerprintV1 parsed = ContractV1Codec.parseContextFingerprint(
                read("context-fingerprint.canonical.valid.json"));

        assertEquals(1, parsed.schemaVersion());
        assertEquals("", parsed.bossEntityId());
        assertEquals("SURFACE", parsed.environment());
        assertEquals(null, parsed.biomeTemperature());
        assertEquals("", parsed.biomePrecipitation());
        assertFalse(parsed.bossBarActive());
        assertFalse(parsed.highAltitude());
        assertFalse(parsed.sheltered());
        assertFalse(parsed.deepUnderground());
    }

    @Test
    @DisplayName("phase 1c optional fields serialize and deserialize with snake_case names")
    void phase1cFieldsRoundTripWithSnakeCaseNames() throws Exception {
        String fixture = read("context-fingerprint.phase1c-fields.valid.json");
        ContextFingerprintV1 parsed = ContractV1Codec.parseContextFingerprint(fixture);
        Map<String, Object> written = ContractJson.asObject(
                ContractJson.parse(ContractV1Codec.writeContextFingerprint(parsed)));

        assertEquals(1, parsed.schemaVersion());
        assertEquals("sailing", parsed.activity());
        assertEquals("minecraft:ender_dragon", parsed.bossEntityId());
        assertEquals("SURFACE", parsed.environment());
        assertEquals(0.0d, parsed.biomeTemperature());
        assertEquals("snow", parsed.biomePrecipitation());
        assertTrue(parsed.bossBarActive());
        assertTrue(parsed.highAltitude());
        assertFalse(parsed.sheltered());
        assertFalse(parsed.deepUnderground());
        assertEquals("minecraft:ender_dragon", written.get("boss_entity_id"));
        assertEquals(0.0d, ((Number) written.get("biome_temperature")).doubleValue());
        assertEquals("snow", written.get("biome_precipitation"));
        assertEquals(Boolean.TRUE, written.get("boss_bar_active"));
        assertEquals(Boolean.TRUE, written.get("high_altitude"));
        assertFalse(written.containsKey("biomeId"));
        assertFalse(written.containsKey("bossEntityId"));

        ContextFingerprintV1 again = ContractV1Codec.parseContextFingerprint(
                ContractV1Codec.writeContextFingerprint(parsed));
        assertEquals(parsed.toDomain(), again.toDomain());
    }

    @Test
    @DisplayName("fingerprints with and without settlement, raid, danger, and moon fields parse")
    void lightweightSignalFieldsAreOptional() throws Exception {
        ContextFingerprintV1 without = ContractV1Codec.parseContextFingerprint(
                read("context-fingerprint.canonical.valid.json"));
        assertFalse(without.nearSettlement());
        assertFalse(without.raidActive());
        assertFalse(without.inDanger());
        assertEquals("", without.dangerReason());
        assertNull(without.moonPhase());

        String fixture = read("context-fingerprint.a8-fields.valid.json");
        ContextFingerprintV1 parsed = ContractV1Codec.parseContextFingerprint(fixture);
        Map<String, Object> written = ContractJson.asObject(
                ContractJson.parse(ContractV1Codec.writeContextFingerprint(parsed)));

        assertTrue(parsed.nearSettlement());
        assertTrue(parsed.raidActive());
        assertTrue(parsed.inDanger());
        assertEquals("low_health", parsed.dangerReason());
        assertEquals(Integer.valueOf(0), parsed.moonPhase());
        assertEquals(Boolean.TRUE, written.get("near_settlement"));
        assertEquals(Boolean.TRUE, written.get("raid_active"));
        assertEquals(Boolean.TRUE, written.get("in_danger"));
        assertEquals("low_health", written.get("danger_reason"));
        assertEquals(0, ((Number) written.get("moon_phase")).intValue());

        ContextFingerprintV1 again = ContractV1Codec.parseContextFingerprint(
                ContractV1Codec.writeContextFingerprint(parsed));
        assertEquals(parsed.toDomain(), again.toDomain());
    }

    @Test
    @DisplayName("absent environment is derived from underground and swimming")
    void absentEnvironmentIsDerived() {
        ContextFingerprintV1 cave = ContractV1Codec.parseContextFingerprint("""
                {
                  "schema_version": 1,
                  "dimension": "minecraft:overworld",
                  "biome": "minecraft:lush_caves",
                  "biome_tags": [],
                  "underground": true,
                  "time_of_day": "day",
                  "weather": "clear",
                  "activity": "swimming",
                  "in_combat": false,
                  "boss": false,
                  "structure_id": null
                }
                """);
        ContextFingerprintV1 underwater = ContractV1Codec.parseContextFingerprint("""
                {
                  "schema_version": 1,
                  "dimension": "minecraft:overworld",
                  "biome": "minecraft:ocean",
                  "biome_tags": [],
                  "underground": false,
                  "time_of_day": "day",
                  "weather": "clear",
                  "activity": "swimming",
                  "in_combat": false,
                  "boss": false,
                  "structure_id": null
                }
                """);

        assertEquals("CAVE", cave.environment());
        assertEquals("UNDERWATER", underwater.environment());
        ContextFingerprintV1 rewritten = ContractV1Codec.parseContextFingerprint(
                ContractV1Codec.writeContextFingerprint(underwater));
        assertEquals("UNDERWATER", rewritten.environment());
    }

    private static String read(String name) throws Exception {
        return Files.readString(EXAMPLES.resolve(name), StandardCharsets.UTF_8);
    }
}
