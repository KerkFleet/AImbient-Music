package com.kerkfleet.aimbientmusic.domain.models;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Immutable extra biome-tag mapping. Custom tags are checked before the
 * built-in category table. Conflicting lists use the spec priority order.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class CustomBiomeTagMapping {

    /**
     * Custom-list priority when several lists match the same biome.
     */
    public static final List<BiomeCategory> PRIORITY = List.of(
            BiomeCategory.UNDERGROUND,
            BiomeCategory.SAVANNA,
            BiomeCategory.JUNGLE,
            BiomeCategory.SWAMP,
            BiomeCategory.FOREST,
            BiomeCategory.MOUNTAIN,
            BiomeCategory.DESERT,
            BiomeCategory.FROZEN,
            BiomeCategory.WATER,
            BiomeCategory.PLAINS);

    private static volatile CustomBiomeTagMapping current = empty();
    private static volatile boolean debugLogging;

    private final Map<String, BiomeCategory> tags;

    private CustomBiomeTagMapping(Map<String, BiomeCategory> tags) {
        this.tags = Map.copyOf(tags);
    }

    /**
     * Empty mapping used when no custom tags are configured.
     *
     * @return empty mapping
     */
    public static CustomBiomeTagMapping empty() {
        return new CustomBiomeTagMapping(Map.of());
    }

    /**
     * Builds a mapping from already-normalized namespaced tags.
     *
     * @param lists category to tag lists, already lowercased {@code namespace:path}
     * @return immutable mapping
     */
    public static CustomBiomeTagMapping of(Map<BiomeCategory, List<String>> lists) {
        Map<String, BiomeCategory> resolved = new LinkedHashMap<>();
        if (lists != null) {
            for (BiomeCategory category : PRIORITY) {
                List<String> entries = lists.get(category);
                if (entries == null) {
                    continue;
                }
                for (String tag : entries) {
                    String normalized = normalizeTag(tag);
                    if (!normalized.isEmpty()) {
                        resolved.putIfAbsent(normalized, category);
                    }
                }
            }
        }
        return new CustomBiomeTagMapping(resolved);
    }

    /**
     * Installs the mapping used by track selection and prompt wording.
     *
     * @param mapping mapping, or null for empty
     * @param debug   true when category decisions should be logged
     */
    public static void install(CustomBiomeTagMapping mapping, boolean debug) {
        current = mapping == null ? empty() : mapping;
        debugLogging = debug;
    }

    /**
     * Restores the empty mapping. Tests call this after installing fixtures.
     */
    public static void reset() {
        current = empty();
        debugLogging = false;
    }

    /**
     * Currently installed mapping.
     *
     * @return mapping, never null
     */
    public static CustomBiomeTagMapping current() {
        return current;
    }

    /**
     * Whether category decisions should be logged.
     *
     * @return debug flag from the last install
     */
    public static boolean debugLogging() {
        return debugLogging;
    }

    /**
     * Category for the first matching custom tag, or {@link BiomeCategory#UNKNOWN}.
     *
     * @param biomeTags namespaced biome tags, or null
     * @return custom category, or UNKNOWN
     */
    public BiomeCategory categoryOf(Set<String> biomeTags) {
        if (biomeTags == null || biomeTags.isEmpty() || tags.isEmpty()) {
            return BiomeCategory.UNKNOWN;
        }
        for (BiomeCategory category : PRIORITY) {
            for (String raw : biomeTags) {
                String normalized = normalizeTag(raw);
                if (normalized.isEmpty()) {
                    continue;
                }
                BiomeCategory mapped = tags.get(normalized);
                if (mapped == category) {
                    return category;
                }
            }
        }
        return BiomeCategory.UNKNOWN;
    }

    /**
     * True when this mapping has at least one custom tag.
     *
     * @return whether any custom tag is present
     */
    public boolean isEmpty() {
        return tags.isEmpty();
    }

    /**
     * Lowercases a namespaced tag and drops a leading {@code #}.
     *
     * @param raw tag text
     * @return {@code namespace:path}, or empty when the value is not a tag
     */
    public static String normalizeTag(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1).trim();
        }
        if (trimmed.isEmpty()) {
            return "";
        }
        String folded = AsciiText.lower(trimmed);
        int colon = folded.indexOf(':');
        if (colon <= 0 || colon == folded.length() - 1 || folded.indexOf(':', colon + 1) >= 0) {
            return "";
        }
        String namespace = folded.substring(0, colon);
        String path = folded.substring(colon + 1);
        if (!isResourcePart(namespace) || !isResourcePart(path)) {
            return "";
        }
        return namespace + ":" + path;
    }

    private static boolean isResourcePart(String part) {
        if (part == null || part.isEmpty()) {
            return false;
        }
        for (int i = 0; i < part.length(); i++) {
            char ch = part.charAt(i);
            if ((ch >= 'a' && ch <= 'z')
                    || (ch >= '0' && ch <= '9')
                    || ch == '_'
                    || ch == '-'
                    || ch == '.'
                    || ch == '/') {
                continue;
            }
            return false;
        }
        return true;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CustomBiomeTagMapping mapping)) {
            return false;
        }
        return tags.equals(mapping.tags);
    }

    @Override
    public int hashCode() {
        return tags.hashCode();
    }

    @Override
    public String toString() {
        return "CustomBiomeTagMapping" + tags;
    }
}
