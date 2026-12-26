package com.kerkfleet.aimbientmusic.library;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Builds {@link ContextFingerprint} tags from JSON, {@code .properties}, or a
 * {@code <bucket>_<tag>_name.ogg} filename.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
final class TagParser {

    private TagParser() {
    }

    static ContextFingerprint fromJsonFile(Path jsonFile) throws IOException {
        return fromJson(readJsonObject(jsonFile));
    }

    static Map<String, Object> readJsonObject(Path jsonFile) throws IOException {
        String text = Files.readString(jsonFile, StandardCharsets.UTF_8);
        return IndexJson.asObject(IndexJson.parse(text));
    }

    static TrackLengthBucket bucketFromJson(Map<String, Object> json) {
        if (json == null) {
            return null;
        }
        TrackLengthBucket bucket = TrackBuckets.fromToken(IndexJson.asString(json.get("bucket"), null));
        if (bucket != null) {
            return bucket;
        }
        return TrackBuckets.fromToken(IndexJson.asString(json.get("length_bucket"), null));
    }

    static ContextFingerprint fromJson(Map<String, Object> json) {
        Map<String, Object> tags = json;
        Object nested = json.get("tags");
        if (nested instanceof Map<?, ?>) {
            tags = IndexJson.asObject(nested);
        }
        boolean underground = IndexJson.asBoolean(tags.get("underground"), false);
        String activity = IndexJson.asString(first(tags, "activity", "currentActivity"), "");
        return new ContextFingerprint(
                IndexJson.asString(tags.get("dimension"), ""),
                IndexJson.asString(first(tags, "biomeId", "biome"), ""),
                biomeTags(tags.get("biomeTags")),
                underground,
                IndexJson.asString(tags.get("timeOfDay"), ""),
                IndexJson.asString(tags.get("weather"), ""),
                activity,
                IndexJson.asBoolean(tags.get("inCombat"), false),
                IndexJson.asBoolean(tags.get("nearBoss"), false),
                nullable(IndexJson.asString(first(tags, "structureId", "nearbyStructure"), null)),
                IndexJson.asString(first(tags, "bossEntityId", "boss_entity_id"), ""),
                environment(tags.get("environment"), underground, activity),
                IndexJson.asDouble(first(tags, "biomeTemperature", "biome_temperature")),
                ContextFingerprint.normalizePrecipitation(
                        IndexJson.asString(first(tags, "biomePrecipitation", "biome_precipitation"), "")),
                IndexJson.asBoolean(first(tags, "bossBarActive", "boss_bar_active"), false),
                IndexJson.asBoolean(first(tags, "highAltitude", "high_altitude"), false),
                IndexJson.asBoolean(tags.get("sheltered"), false),
                IndexJson.asBoolean(first(tags, "deepUnderground", "deep_underground"), false),
                IndexJson.asBoolean(first(tags, "nearSettlement", "near_settlement"), false),
                IndexJson.asBoolean(first(tags, "raidActive", "raid_active"), false),
                IndexJson.asBoolean(first(tags, "inDanger", "in_danger"), false),
                ContextFingerprint.normalizeDangerReason(
                        IndexJson.asString(first(tags, "dangerReason", "danger_reason"), "")),
                moonPhase(first(tags, "moonPhase", "moon_phase")));
    }

    static ContextFingerprint fromProperties(Path propertiesFile) throws IOException {
        Properties meta = new Properties();
        try (InputStream in = Files.newInputStream(propertiesFile)) {
            meta.load(in);
        }
        String biome = text(meta, "biomeCategory");
        if (biome == null) {
            biome = text(meta, "biomeId");
        }
        Set<String> biomeTags = biome == null ? Set.of() : Set.of(biome);
        boolean underground = Boolean.parseBoolean(meta.getProperty("underground", "false"));
        String activity = emptyIfNull(text(meta, "currentActivity"));
        return new ContextFingerprint(
                emptyIfNull(text(meta, "dimension")),
                emptyIfNull(biome),
                biomeTags,
                underground,
                emptyIfNull(text(meta, "timeOfDay")),
                emptyIfNull(text(meta, "weather")),
                activity,
                Boolean.parseBoolean(meta.getProperty("inCombat", "false")),
                Boolean.parseBoolean(meta.getProperty("nearBoss", "false")),
                text(meta, "nearbyStructure"),
                emptyIfNull(firstText(meta, "bossEntityId", "boss_entity_id")),
                environment(text(meta, "environment"), underground, activity),
                parseTemperature(firstText(meta, "biomeTemperature", "biome_temperature")),
                ContextFingerprint.normalizePrecipitation(
                        emptyIfNull(firstText(meta, "biomePrecipitation", "biome_precipitation"))),
                Boolean.parseBoolean(firstProperty(meta, "bossBarActive", "boss_bar_active", "false")),
                Boolean.parseBoolean(firstProperty(meta, "highAltitude", "high_altitude", "false")),
                Boolean.parseBoolean(meta.getProperty("sheltered", "false")),
                Boolean.parseBoolean(firstProperty(meta, "deepUnderground", "deep_underground", "false")),
                Boolean.parseBoolean(firstProperty(meta, "nearSettlement", "near_settlement", "false")),
                Boolean.parseBoolean(firstProperty(meta, "raidActive", "raid_active", "false")),
                Boolean.parseBoolean(firstProperty(meta, "inDanger", "in_danger", "false")),
                ContextFingerprint.normalizeDangerReason(
                        emptyIfNull(firstText(meta, "dangerReason", "danger_reason"))),
                moonPhase(firstText(meta, "moonPhase", "moon_phase")));
    }

    static FilenameTags fromFileName(String fileName) {
        String base = stripExtension(fileName);
        String[] parts = base.split("_", 3);
        if (parts.length < 3) {
            return new FilenameTags(null, NeutralTags.INSTANCE);
        }
        TrackLengthBucket bucket = TrackBuckets.fromToken(parts[0]);
        if (bucket == null) {
            return new FilenameTags(null, NeutralTags.INSTANCE);
        }
        String tag = parts[1] == null ? "" : parts[1].trim();
        if (tag.isEmpty()) {
            return new FilenameTags(bucket, NeutralTags.INSTANCE);
        }
        String folded = AsciiText.lower(tag);
        boolean combat = "combat".equals(folded);
        boolean boss = "boss".equals(folded);
        String biomeId = combat ? "" : tag;
        Set<String> biomeTags = combat ? Set.of() : Set.of(tag);
        ContextFingerprint tags = new ContextFingerprint(
                "",
                biomeId,
                biomeTags,
                false,
                "",
                "",
                tag,
                combat,
                boss,
                null);
        return new FilenameTags(bucket, tags);
    }

    static boolean generatedFromProperties(Path propertiesFile) throws IOException {
        Properties meta = new Properties();
        try (InputStream in = Files.newInputStream(propertiesFile)) {
            meta.load(in);
        }
        String generated = text(meta, "generated");
        return generated == null || Boolean.parseBoolean(generated);
    }

    static long durationFromProperties(Path propertiesFile) throws IOException {
        Properties meta = new Properties();
        try (InputStream in = Files.newInputStream(propertiesFile)) {
            meta.load(in);
        }
        String duration = text(meta, "durationMillis");
        if (duration == null) {
            return -1L;
        }
        try {
            return Long.parseLong(duration);
        } catch (NumberFormatException ex) {
            return -1L;
        }
    }

    static String idFromProperties(Path propertiesFile) throws IOException {
        Properties meta = new Properties();
        try (InputStream in = Files.newInputStream(propertiesFile)) {
            meta.load(in);
        }
        return text(meta, "id");
    }

    private static Object first(Map<String, Object> map, String primary, String secondary) {
        if (map.containsKey(primary)) {
            return map.get(primary);
        }
        return map.get(secondary);
    }

    private static String environment(Object value, boolean underground, String activity) {
        if (value == null) {
            return ContextFingerprint.defaultEnvironment(underground, activity);
        }
        return ContextFingerprint.normalizeEnvironment(String.valueOf(value), underground, activity);
    }

    private static String firstText(Properties meta, String primary, String secondary) {
        String value = text(meta, primary);
        if (value != null) {
            return value;
        }
        return text(meta, secondary);
    }

    private static String firstProperty(Properties meta, String primary, String secondary, String fallback) {
        String value = meta.getProperty(primary);
        if (value != null) {
            return value;
        }
        value = meta.getProperty(secondary);
        return value == null ? fallback : value;
    }

    private static Integer moonPhase(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return ContextFingerprint.normalizeMoonPhase(Integer.valueOf(number.intValue()));
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return ContextFingerprint.normalizeMoonPhase(Integer.valueOf(text.trim()));
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

    private static Double parseTemperature(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Double.valueOf(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Set<String> biomeTags(Object value) {
        if (value instanceof List<?> list) {
            Set<String> tags = new LinkedHashSet<>();
            for (Object item : list) {
                if (item != null) {
                    String text = String.valueOf(item).trim();
                    if (!text.isEmpty()) {
                        tags.add(text);
                    }
                }
            }
            return tags;
        }
        if (value instanceof String text && !text.isBlank()) {
            return Set.of(text.trim());
        }
        return Set.of();
    }

    private static String text(Properties meta, String key) {
        String value = meta.getProperty(key);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String emptyIfNull(String value) {
        return value == null ? "" : value;
    }

    private static String nullable(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }

    static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot <= 0) {
            return fileName;
        }
        return fileName.substring(0, dot);
    }

    record FilenameTags(TrackLengthBucket bucket, ContextFingerprint tags) {
    }
}
