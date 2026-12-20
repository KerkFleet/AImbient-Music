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
        String text = Files.readString(jsonFile, StandardCharsets.UTF_8);
        return fromJson(IndexJson.asObject(IndexJson.parse(text)));
    }

    static ContextFingerprint fromJson(Map<String, Object> json) {
        Map<String, Object> tags = json;
        Object nested = json.get("tags");
        if (nested instanceof Map<?, ?>) {
            tags = IndexJson.asObject(nested);
        }
        return new ContextFingerprint(
                IndexJson.asString(tags.get("dimension"), ""),
                IndexJson.asString(first(tags, "biomeId", "biome"), ""),
                biomeTags(tags.get("biomeTags")),
                IndexJson.asBoolean(tags.get("underground"), false),
                IndexJson.asString(tags.get("timeOfDay"), ""),
                IndexJson.asString(tags.get("weather"), ""),
                IndexJson.asString(first(tags, "activity", "currentActivity"), ""),
                IndexJson.asBoolean(tags.get("inCombat"), false),
                IndexJson.asBoolean(tags.get("nearBoss"), false),
                nullable(IndexJson.asString(first(tags, "structureId", "nearbyStructure"), null)));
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
        return new ContextFingerprint(
                emptyIfNull(text(meta, "dimension")),
                emptyIfNull(biome),
                biomeTags,
                Boolean.parseBoolean(meta.getProperty("underground", "false")),
                emptyIfNull(text(meta, "timeOfDay")),
                emptyIfNull(text(meta, "weather")),
                emptyIfNull(text(meta, "currentActivity")),
                Boolean.parseBoolean(meta.getProperty("inCombat", "false")),
                Boolean.parseBoolean(meta.getProperty("nearBoss", "false")),
                text(meta, "nearbyStructure"));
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
        ContextFingerprint tags = new ContextFingerprint(
                "",
                tag,
                Set.of(tag),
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
