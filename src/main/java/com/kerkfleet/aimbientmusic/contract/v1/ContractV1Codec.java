package com.kerkfleet.aimbientmusic.contract.v1;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.kerkfleet.aimbientmusic.configuration.ConnectionUrls;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Encodes and decodes {@code v1} contract payloads.
 *
 * Unknown fields are ignored. Unknown enum values become neutral. Catalog
 * entries are skipped only when they are unusable.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ContractV1Codec {

    private static final Set<String> TIME_OF_DAY = Set.of("dawn", "day", "dusk", "night");
    private static final Set<String> WEATHER = Set.of("clear", "rain", "snow", "thunderstorm");

    private ContractV1Codec() {
    }

    /**
     * Parses a context fingerprint document.
     *
     * @param json JSON text
     * @return fingerprint
     */
    public static ContextFingerprintV1 parseContextFingerprint(String json) {
        return readFingerprint(requireObject(parse(json), "context fingerprint"));
    }

    /**
     * Serializes a context fingerprint.
     *
     * @param fingerprint fingerprint
     * @return JSON text
     */
    public static String writeContextFingerprint(ContextFingerprintV1 fingerprint) {
        return ContractJson.stringify(fingerprintMap(fingerprint));
    }

    /**
     * Parses a catalog document. Unusable entries are skipped.
     *
     * @param json JSON text
     * @return catalog
     */
    public static CatalogV1 parseCatalog(String json) {
        Map<String, Object> object = requireObject(parse(json), "catalog");
        requireSchemaVersion(object);
        List<CatalogTrackV1> tracks = new ArrayList<>();
        Object rawTracks = object.get("tracks");
        if (rawTracks != null) {
            for (Object entry : ContractJson.asArray(rawTracks)) {
                CatalogTrackV1 track = readCatalogTrack(entry);
                if (track != null) {
                    tracks.add(track);
                }
            }
        }
        return new CatalogV1(
                ContextFingerprintV1.SCHEMA_VERSION,
                ContractJson.asString(object.get("catalog_version"), ""),
                ContractJson.asString(object.get("generated_at"), ""),
                tracks);
    }

    /**
     * Serializes a catalog document.
     *
     * @param catalog document to serialize
     * @return JSON text
     */
    public static String writeCatalog(CatalogV1 catalog) {
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("schema_version", catalog.schemaVersion());
        object.put("catalog_version", catalog.catalogVersion());
        object.put("generated_at", catalog.generatedAt());
        List<Object> tracks = new ArrayList<>();
        for (CatalogTrackV1 track : catalog.tracks()) {
            tracks.add(catalogTrackMap(track));
        }
        object.put("tracks", tracks);
        return ContractJson.stringify(object);
    }

    /**
     * Parses an account status document.
     *
     * @param json JSON text
     * @return account status
     */
    public static AccountStatusV1 parseAccountStatus(String json) {
        Map<String, Object> object = requireObject(parse(json), "account status");
        requireSchemaVersion(object);
        return new AccountStatusV1(
                ContextFingerprintV1.SCHEMA_VERSION,
                readAccountTier(object.get("tier")),
                ContractJson.asBoolean(object.get("generation_allowed"), false),
                readNullableInt(object.get("credits_remaining")),
                readNullableString(object.get("catalog_url")));
    }

    /**
     * Serializes an account status document.
     *
     * @param status account status
     * @return JSON text
     */
    public static String writeAccountStatus(AccountStatusV1 status) {
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("schema_version", status.schemaVersion());
        object.put("tier", status.tier().wireValue());
        object.put("generation_allowed", status.generationAllowed());
        object.put("credits_remaining", status.creditsRemaining());
        object.put("catalog_url", status.catalogUrl());
        return ContractJson.stringify(object);
    }

    /**
     * Parses a generate request. Prompt text is never read.
     *
     * @param json JSON text
     * @return generate request
     */
    public static GenerateRequestV1 parseGenerateRequest(String json) {
        Map<String, Object> object = requireObject(parse(json), "generate request");
        requireSchemaVersion(object);
        Object fingerprint = object.get("fingerprint");
        if (!(fingerprint instanceof Map<?, ?>)) {
            throw new ContractParseException("Generate request is missing fingerprint");
        }
        TrackLengthBucket bucket = readLengthBucket(object.get("length_bucket"));
        if (bucket == null) {
            throw new ContractParseException("Generate request has unusable length_bucket");
        }
        return new GenerateRequestV1(
                ContextFingerprintV1.SCHEMA_VERSION,
                readFingerprint(ContractJson.asObject(fingerprint)),
                bucket,
                ContractJson.asBoolean(object.get("loopable"), false));
    }

    /**
     * Serializes a generate request. The payload contains no prompt field.
     *
     * @param request generate request
     * @return JSON text
     */
    public static String writeGenerateRequest(GenerateRequestV1 request) {
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("schema_version", request.schemaVersion());
        object.put("fingerprint", fingerprintMap(request.fingerprint()));
        object.put("length_bucket", request.lengthBucket().name());
        object.put("loopable", request.loopable());
        return ContractJson.stringify(object);
    }

    /**
     * Parses a generate success response.
     *
     * @param json JSON text
     * @return generate response
     */
    public static GenerateResponseV1 parseGenerateResponse(String json) {
        Map<String, Object> object = requireObject(parse(json), "generate response");
        requireSchemaVersion(object);
        String trackId = ContractJson.asString(object.get("track_id"), "");
        String downloadUrl = ContractJson.asString(object.get("download_url"), "");
        String sha256 = ContractJson.asString(object.get("sha256"), "");
        if (trackId.isBlank() || downloadUrl.isBlank() || !isAllowedUrl(downloadUrl) || sha256.isBlank()) {
            throw new ContractParseException("Generate response is unusable");
        }
        Object fingerprint = object.get("fingerprint");
        if (!(fingerprint instanceof Map<?, ?>)) {
            throw new ContractParseException("Generate response is missing fingerprint");
        }
        return new GenerateResponseV1(
                ContextFingerprintV1.SCHEMA_VERSION,
                trackId,
                downloadUrl,
                sha256,
                asDouble(object.get("duration_sec"), 0.0d),
                readLengthBucket(object.get("length_bucket")),
                ContractJson.asBoolean(object.get("loopable"), false),
                readFingerprint(ContractJson.asObject(fingerprint)),
                readNullableInt(object.get("credits_remaining")));
    }

    /**
     * Serializes a generate success response.
     *
     * @param response generate response
     * @return JSON text
     */
    public static String writeGenerateResponse(GenerateResponseV1 response) {
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("schema_version", response.schemaVersion());
        object.put("track_id", response.trackId());
        object.put("download_url", response.downloadUrl());
        object.put("sha256", response.sha256());
        object.put("duration_sec", response.durationSec());
        object.put("length_bucket",
                response.lengthBucket() == null ? null : response.lengthBucket().name());
        object.put("loopable", response.loopable());
        object.put("fingerprint", fingerprintMap(response.fingerprint()));
        object.put("credits_remaining", response.creditsRemaining());
        return ContractJson.stringify(object);
    }

    /**
     * Parses a structured error body.
     *
     * @param json JSON text
     * @return error body
     */
    public static ErrorBodyV1 parseError(String json) {
        Map<String, Object> object = requireObject(parse(json), "error");
        requireSchemaVersion(object);
        String error = ContractJson.asString(object.get("error"), "");
        if (error.isBlank()) {
            throw new ContractParseException("Error body is missing error");
        }
        return new ErrorBodyV1(
                ContextFingerprintV1.SCHEMA_VERSION,
                error,
                ContractJson.asString(object.get("message"), ""));
    }

    /**
     * Serializes a structured error body.
     *
     * @param error error body
     * @return JSON text
     */
    public static String writeError(ErrorBodyV1 error) {
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("schema_version", error.schemaVersion());
        object.put("error", error.error());
        object.put("message", error.message());
        return ContractJson.stringify(object);
    }

    static ContextFingerprintV1 readFingerprint(Map<String, Object> object) {
        requireSchemaVersion(object);
        boolean underground = ContractJson.asBoolean(object.get("underground"), false);
        String activity = ContractJson.asString(object.get("activity"), "");
        return new ContextFingerprintV1(
                ContextFingerprintV1.SCHEMA_VERSION,
                ContractJson.asString(object.get("dimension"), ""),
                ContractJson.asString(object.get("biome"), ""),
                readStringList(object.get("biome_tags")),
                underground,
                neutralize(ContractJson.asString(object.get("time_of_day"), ""), TIME_OF_DAY),
                neutralize(ContractJson.asString(object.get("weather"), ""), WEATHER),
                activity,
                ContractJson.asBoolean(object.get("in_combat"), false),
                ContractJson.asBoolean(object.get("boss"), false),
                readNullableString(object.get("structure_id")),
                ContractJson.asString(object.get("boss_entity_id"), ""),
                readEnvironment(object.get("environment"), underground, activity),
                readNullableDouble(object.get("biome_temperature")),
                ContextFingerprint.normalizePrecipitation(
                        ContractJson.asString(object.get("biome_precipitation"), "")),
                ContractJson.asBoolean(object.get("boss_bar_active"), false),
                ContractJson.asBoolean(object.get("high_altitude"), false),
                ContractJson.asBoolean(object.get("sheltered"), false),
                ContractJson.asBoolean(object.get("deep_underground"), false),
                ContractJson.asBoolean(object.get("near_settlement"), false),
                ContractJson.asBoolean(object.get("raid_active"), false),
                ContractJson.asBoolean(object.get("in_danger"), false),
                ContextFingerprint.normalizeDangerReason(
                        ContractJson.asString(object.get("danger_reason"), "")),
                readMoonPhase(object.get("moon_phase")));
    }

    static Map<String, Object> fingerprintMap(ContextFingerprintV1 fingerprint) {
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("schema_version", fingerprint.schemaVersion());
        object.put("dimension", fingerprint.dimension());
        object.put("biome", fingerprint.biome());
        object.put("biome_tags", new ArrayList<>(fingerprint.biomeTags()));
        object.put("underground", fingerprint.underground());
        object.put("time_of_day", fingerprint.timeOfDay());
        object.put("weather", fingerprint.weather());
        object.put("activity", fingerprint.activity());
        object.put("in_combat", fingerprint.inCombat());
        object.put("boss", fingerprint.boss());
        object.put("structure_id", fingerprint.structureId());
        writeOptionalFingerprintFields(object, fingerprint);
        return object;
    }

    private static void writeOptionalFingerprintFields(
            Map<String, Object> object, ContextFingerprintV1 fingerprint) {
        if (!fingerprint.bossEntityId().isEmpty()) {
            object.put("boss_entity_id", fingerprint.bossEntityId());
        }
        String derived = ContextFingerprint.defaultEnvironment(
                fingerprint.underground(), fingerprint.activity());
        if (!derived.equals(fingerprint.environment())) {
            object.put("environment", fingerprint.environment());
        }
        if (fingerprint.biomeTemperature() != null) {
            object.put("biome_temperature", fingerprint.biomeTemperature());
        }
        if (!fingerprint.biomePrecipitation().isEmpty()) {
            object.put("biome_precipitation", fingerprint.biomePrecipitation());
        }
        if (fingerprint.bossBarActive()) {
            object.put("boss_bar_active", Boolean.TRUE);
        }
        if (fingerprint.highAltitude()) {
            object.put("high_altitude", Boolean.TRUE);
        }
        if (fingerprint.sheltered()) {
            object.put("sheltered", Boolean.TRUE);
        }
        if (fingerprint.deepUnderground()) {
            object.put("deep_underground", Boolean.TRUE);
        }
        if (fingerprint.nearSettlement()) {
            object.put("near_settlement", Boolean.TRUE);
        }
        if (fingerprint.raidActive()) {
            object.put("raid_active", Boolean.TRUE);
        }
        if (fingerprint.inDanger()) {
            object.put("in_danger", Boolean.TRUE);
        }
        if (!fingerprint.dangerReason().isEmpty()) {
            object.put("danger_reason", fingerprint.dangerReason());
        }
        if (fingerprint.moonPhase() != null) {
            object.put("moon_phase", fingerprint.moonPhase());
        }
    }

    private static Integer readMoonPhase(Object value) {
        if (value instanceof Number number) {
            return ContextFingerprint.normalizeMoonPhase(Integer.valueOf(number.intValue()));
        }
        return null;
    }

    private static String readEnvironment(Object value, boolean underground, String activity) {
        if (value == null) {
            return ContextFingerprint.defaultEnvironment(underground, activity);
        }
        return ContextFingerprint.normalizeEnvironment(
                ContractJson.asString(value, ""), underground, activity);
    }

    private static Double readNullableDouble(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return null;
    }

    private static CatalogTrackV1 readCatalogTrack(Object entry) {
        if (!(entry instanceof Map<?, ?>)) {
            return null;
        }
        Map<String, Object> object = ContractJson.asObject(entry);
        String trackId = ContractJson.asString(object.get("track_id"), "");
        String url = ContractJson.asString(object.get("url"), "");
        if (trackId.isBlank() || url.isBlank() || !isAllowedUrl(url)) {
            return null;
        }
        Object fingerprint = object.get("fingerprint");
        if (!(fingerprint instanceof Map<?, ?>)) {
            return null;
        }
        try {
            return new CatalogTrackV1(
                    trackId,
                    readCatalogTier(object),
                    url,
                    ContractJson.asString(object.get("sha256"), ""),
                    asDouble(object.get("duration_sec"), 0.0d),
                    readLengthBucket(object.get("length_bucket")),
                    ContractJson.asBoolean(object.get("loopable"), false),
                    readFingerprint(ContractJson.asObject(fingerprint)),
                    ContractJson.asString(object.get("license_source"), ""));
        } catch (ContractParseException ex) {
            return null;
        }
    }

    private static Map<String, Object> catalogTrackMap(CatalogTrackV1 track) {
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("track_id", track.trackId());
        if (track.tier() != null) {
            object.put("tier", track.tier().wireValue());
        }
        object.put("url", track.url());
        object.put("sha256", track.sha256());
        object.put("duration_sec", track.durationSec());
        object.put("length_bucket",
                track.lengthBucket() == null ? null : track.lengthBucket().name());
        object.put("loopable", track.loopable());
        object.put("fingerprint", fingerprintMap(track.fingerprint()));
        object.put("license_source", track.licenseSource());
        return object;
    }

    private static CatalogTier readCatalogTier(Map<String, Object> object) {
        if (!object.containsKey("tier") || object.get("tier") == null) {
            return null;
        }
        String raw = ContractJson.asString(object.get("tier"), "");
        if ("free_pack".equals(raw)) {
            return CatalogTier.FREE_PACK;
        }
        return CatalogTier.LIBRARY_PASS;
    }

    private static AccountTier readAccountTier(Object value) {
        String raw = ContractJson.asString(value, "");
        if ("LIBRARY_PASS".equals(raw)) {
            return AccountTier.LIBRARY_PASS;
        }
        return AccountTier.FREE;
    }

    private static TrackLengthBucket readLengthBucket(Object value) {
        String raw = ContractJson.asString(value, "");
        if (raw.isBlank()) {
            return null;
        }
        try {
            return TrackLengthBucket.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static List<String> readStringList(Object value) {
        if (!(value instanceof List<?> list)) {
            return List.of();
        }
        List<String> tags = new ArrayList<>();
        for (Object item : list) {
            if (item != null) {
                tags.add(String.valueOf(item));
            }
        }
        return tags;
    }

    private static String neutralize(String value, Set<String> allowed) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return allowed.contains(value) ? value : "";
    }

    private static Integer readNullableInt(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return null;
    }

    private static String readNullableString(Object value) {
        if (value == null) {
            return null;
        }
        return String.valueOf(value);
    }

    private static double asDouble(Object value, double fallback) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return fallback;
    }

    private static boolean isAllowedUrl(String url) {
        try {
            return ConnectionUrls.isAllowed(URI.create(url));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static Object parse(String json) {
        try {
            return ContractJson.parse(json);
        } catch (RuntimeException ex) {
            throw new ContractParseException("Malformed JSON", ex);
        }
    }

    private static Map<String, Object> requireObject(Object value, String label) {
        if (!(value instanceof Map<?, ?>)) {
            throw new ContractParseException("Expected JSON object for " + label);
        }
        return ContractJson.asObject(value);
    }

    private static void requireSchemaVersion(Map<String, Object> object) {
        if (!object.containsKey("schema_version")) {
            throw new ContractParseException("Missing schema_version");
        }
        int version = ContractJson.asInt(object.get("schema_version"), -1);
        if (version != ContextFingerprintV1.SCHEMA_VERSION) {
            throw new ContractParseException("Unsupported schema_version: " + version);
        }
    }
}
