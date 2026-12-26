package com.kerkfleet.aimbientmusic.contract.v1;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;

/**
 * Loads the shared biome category table and resolves exact ids, then fallbacks.
 *
 * Missing or unreadable contract data uses the built-in copy and never throws
 * to callers.
 */
public final class BiomeCategoryTable {

    static final String RESOURCE = "/contracts/v1/biome-categories.json";

    private static final Logger LOGGER = LogManager.getLogger(BiomeCategoryTable.class);
    private static final String BUILTIN_JSON = """
{
  "schema_version": 1,
  "exact_ids": {
    "badlands": "DESERT",
    "bamboo_jungle": "JUNGLE",
    "basalt_deltas": "NETHER",
    "beach": "WATER",
    "birch_forest": "FOREST",
    "cherry_grove": "FOREST",
    "cold_ocean": "WATER",
    "crimson_forest": "NETHER",
    "dark_forest": "FOREST",
    "deep_cold_ocean": "WATER",
    "deep_dark": "UNDERGROUND",
    "deep_frozen_ocean": "WATER",
    "deep_lukewarm_ocean": "WATER",
    "deep_ocean": "WATER",
    "desert": "DESERT",
    "dripstone_caves": "UNDERGROUND",
    "end_barrens": "END",
    "end_highlands": "END",
    "end_midlands": "END",
    "eroded_badlands": "DESERT",
    "flower_forest": "FOREST",
    "forest": "FOREST",
    "frozen_ocean": "FROZEN",
    "frozen_peaks": "MOUNTAIN",
    "frozen_river": "FROZEN",
    "grove": "FROZEN",
    "ice_spikes": "FROZEN",
    "jagged_peaks": "MOUNTAIN",
    "jungle": "JUNGLE",
    "lukewarm_ocean": "WATER",
    "lush_caves": "UNDERGROUND",
    "mangrove_swamp": "SWAMP",
    "meadow": "PLAINS",
    "mountains": "MOUNTAIN",
    "mushroom_fields": "PLAINS",
    "nether_wastes": "NETHER",
    "ocean": "WATER",
    "old_growth_birch_forest": "FOREST",
    "old_growth_pine_taiga": "FOREST",
    "old_growth_spruce_taiga": "FOREST",
    "plains": "PLAINS",
    "river": "WATER",
    "savanna": "SAVANNA",
    "savanna_plateau": "SAVANNA",
    "small_end_islands": "END",
    "snowy_beach": "FROZEN",
    "snowy_plains": "FROZEN",
    "snowy_slopes": "MOUNTAIN",
    "snowy_taiga": "FROZEN",
    "soul_sand_valley": "NETHER",
    "sparse_jungle": "JUNGLE",
    "stony_peaks": "MOUNTAIN",
    "stony_shore": "MOUNTAIN",
    "sunflower_plains": "PLAINS",
    "swamp": "SWAMP",
    "taiga": "FOREST",
    "the_end": "END",
    "the_void": "END",
    "warm_ocean": "WATER",
    "warped_forest": "NETHER",
    "windswept_forest": "FOREST",
    "windswept_gravelly_hills": "MOUNTAIN",
    "windswept_hills": "MOUNTAIN",
    "windswept_savanna": "SAVANNA",
    "wooded_badlands": "DESERT"
  },
  "token_fallbacks": [
    {
      "id": "nether",
      "match": "token",
      "tokens": ["basalt", "crimson", "nether", "soul_sand", "warped"],
      "category": "NETHER"
    },
    {
      "id": "end",
      "match": "token",
      "tokens": ["end", "end_barrens", "end_highlands", "end_midlands", "small_end_islands", "the_end"],
      "category": "END"
    },
    {
      "id": "underground",
      "match": "token",
      "tokens": ["cave", "deep_dark", "dripstone", "underground"],
      "category": "UNDERGROUND"
    },
    {
      "id": "jungle",
      "match": "token",
      "tokens": ["bamboo", "jungle"],
      "category": "JUNGLE"
    },
    {
      "id": "swamp",
      "match": "token",
      "tokens": ["mangrove", "swamp"],
      "category": "SWAMP"
    },
    {
      "id": "savanna",
      "match": "token",
      "tokens": ["savanna"],
      "category": "SAVANNA"
    },
    {
      "id": "desert",
      "match": "token",
      "tokens": ["badlands", "desert"],
      "category": "DESERT"
    },
    {
      "id": "taiga",
      "match": "token",
      "tokens": ["taiga"],
      "category": "FOREST"
    },
    {
      "id": "grove_exact",
      "match": "exact",
      "tokens": ["grove"],
      "category": "FROZEN"
    },
    {
      "id": "grove",
      "match": "contains",
      "tokens": ["grove"],
      "category": "FOREST"
    },
    {
      "id": "beach",
      "match": "token",
      "tokens": ["beach"],
      "category": "WATER"
    },
    {
      "id": "stony",
      "match": "token",
      "tokens": ["stony", "stony_shore"],
      "category": "MOUNTAIN"
    },
    {
      "id": "mountain",
      "match": "token",
      "tokens": ["hill", "mountain", "peak", "slope", "windswept"],
      "category": "MOUNTAIN"
    },
    {
      "id": "water",
      "match": "token",
      "tokens": ["aquatic", "ocean", "river"],
      "category": "WATER"
    },
    {
      "id": "forest",
      "match": "token",
      "tokens": ["birch", "dark_oak", "forest", "wooded"],
      "category": "FOREST"
    },
    {
      "id": "plains",
      "match": "token",
      "tokens": ["meadow", "plains", "sunflower"],
      "category": "PLAINS"
    },
    {
      "id": "frozen",
      "match": "token",
      "tokens": ["frozen", "ice", "snow"],
      "category": "FROZEN"
    }
  ],
  "tag_fallbacks": [
    {
      "id": "is_cave",
      "tags": ["is_cave", "is_underground"],
      "category": "UNDERGROUND"
    },
    {
      "id": "is_jungle",
      "tags": ["is_jungle", "jungle"],
      "category": "JUNGLE"
    },
    {
      "id": "is_savanna",
      "tags": ["is_savanna", "savanna"],
      "category": "SAVANNA"
    },
    {
      "id": "is_swamp",
      "tags": ["is_swamp", "swamp"],
      "category": "SWAMP"
    },
    {
      "id": "is_taiga",
      "tags": ["forest", "is_birch", "is_coniferous", "is_forest", "is_taiga", "taiga"],
      "category": "FOREST"
    },
    {
      "id": "is_mountain",
      "tags": [
        "is_hill",
        "is_mountain",
        "is_mountain_peak",
        "is_mountain_slope",
        "is_peak",
        "is_windswept",
        "mountain"
      ],
      "category": "MOUNTAIN"
    },
    {
      "id": "is_beach",
      "tags": [
        "beach",
        "is_beach",
        "is_deep_ocean",
        "is_ocean",
        "is_river",
        "is_water",
        "ocean",
        "river"
      ],
      "category": "WATER"
    },
    {
      "id": "is_desert",
      "tags": ["desert", "is_badlands", "is_desert", "is_sandy"],
      "category": "DESERT"
    },
    {
      "id": "is_plains",
      "tags": ["is_floral", "is_meadow", "is_plains"],
      "category": "PLAINS"
    },
    {
      "id": "is_frozen",
      "tags": ["is_cold", "is_cold_overworld", "is_frozen", "is_snowy", "snowy"],
      "category": "FROZEN"
    },
    {
      "id": "is_nether",
      "tags": ["is_nether", "nether"],
      "category": "NETHER"
    },
    {
      "id": "is_end",
      "tags": ["end", "is_end"],
      "category": "END"
    }
  ]
}
""";

    private static Table table;
    private static boolean fallbackLogged;
    private static String overrideJson;
    private static boolean overrideMissing;

    private BiomeCategoryTable() {
    }

    /**
     * Exact biome id first, then shared token fallbacks, then tag fallbacks.
     *
     * @param biomeId biome id, namespaced or bare
     * @param tags biome tags, or {@code null}
     * @return derived category, or {@link BiomeCategory#UNKNOWN}
     */
    public static BiomeCategory categoryOf(String biomeId, Set<String> tags) {
        Table loaded = table();
        String key = sanitizeId(biomeId);
        BiomeCategory fromBiome = loaded.exactIds.get(key);
        if (fromBiome != null) {
            return fromBiome;
        }
        BiomeCategory fromTokens = categoryFromTokenFallbacks(key, loaded.tokenFallbacks);
        if (fromTokens != BiomeCategory.UNKNOWN) {
            return fromTokens;
        }
        return categoryFromTagFallbacks(tags, loaded.tagFallbacks);
    }

    /**
     * Clears the cached table so tests can reload missing or unreadable data.
     */
    public static synchronized void reset() {
        table = null;
        fallbackLogged = false;
        overrideJson = null;
        overrideMissing = false;
    }

    /**
     * Forces the next load to behave as a missing contract file.
     */
    public static synchronized void useMissingForTests() {
        table = null;
        fallbackLogged = false;
        overrideJson = null;
        overrideMissing = true;
    }

    /**
     * Forces the next load to parse {@code json}, including unreadable payloads.
     *
     * @param json replacement contract text, or {@code null} for a missing file
     */
    public static synchronized void useJsonForTests(String json) {
        table = null;
        fallbackLogged = false;
        overrideMissing = json == null;
        overrideJson = json;
    }

    static synchronized Table table() {
        if (table == null) {
            table = load();
        }
        return table;
    }

    private static Table load() {
        try {
            String json = readSource();
            return parse(json);
        } catch (IOException | RuntimeException ex) {
            logFallback();
            return parse(BUILTIN_JSON);
        }
    }

    private static String readSource() throws IOException {
        if (overrideMissing) {
            throw new IOException("biome-categories.json missing");
        }
        if (overrideJson != null) {
            return overrideJson;
        }
        try (InputStream in = BiomeCategoryTable.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IOException("biome-categories.json missing from classpath");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void logFallback() {
        if (fallbackLogged) {
            return;
        }
        LOGGER.warn("biome-categories.json missing or unreadable; using built-in copy");
        fallbackLogged = true;
    }

    static Table parse(String json) {
        Map<String, Object> parsed = ContractJson.asObject(ContractJson.parse(json));
        Map<String, BiomeCategory> exactIds = parseExactIds(parsed.get("exact_ids"));
        List<TokenRule> tokenFallbacks = parseTokenFallbacks(parsed.get("token_fallbacks"));
        List<TagRule> tagFallbacks = parseTagFallbacks(parsed.get("tag_fallbacks"));
        return new Table(exactIds, tokenFallbacks, tagFallbacks);
    }

    private static Map<String, BiomeCategory> parseExactIds(Object raw) {
        Map<String, Object> object = ContractJson.asObject(raw);
        if (object.isEmpty()) {
            throw new IllegalArgumentException("exact_ids must be a non-empty object");
        }
        Map<String, BiomeCategory> exactIds = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : object.entrySet()) {
            if (!(entry.getValue() instanceof String categoryName)) {
                throw new IllegalArgumentException("exact_ids entries must be strings");
            }
            String sanitized = sanitizeId(entry.getKey());
            BiomeCategory category = parseCategory(categoryName);
            if (sanitized.isEmpty() || category == BiomeCategory.UNKNOWN) {
                throw new IllegalArgumentException("exact_ids contains an unknown biome or category");
            }
            exactIds.put(sanitized, category);
        }
        return Map.copyOf(exactIds);
    }

    private static List<TokenRule> parseTokenFallbacks(Object raw) {
        List<Object> items = ContractJson.asArray(raw);
        if (items.isEmpty()) {
            throw new IllegalArgumentException("token_fallbacks must be a non-empty list");
        }
        List<TokenRule> rules = new ArrayList<>();
        for (Object item : items) {
            Map<String, Object> rule = ContractJson.asObject(item);
            String match = ContractJson.asString(rule.get("match"), "");
            if (!"token".equals(match) && !"exact".equals(match) && !"contains".equals(match)) {
                throw new IllegalArgumentException("token fallback match is invalid");
            }
            List<String> tokens = parseStringList(rule.get("tokens"), "token fallback tokens");
            BiomeCategory category = parseCategory(ContractJson.asString(rule.get("category"), ""));
            if (category == BiomeCategory.UNKNOWN) {
                throw new IllegalArgumentException("token fallback category is invalid");
            }
            rules.add(new TokenRule(match, tokens, category));
        }
        return List.copyOf(rules);
    }

    private static List<TagRule> parseTagFallbacks(Object raw) {
        List<Object> items = ContractJson.asArray(raw);
        if (items.isEmpty()) {
            throw new IllegalArgumentException("tag_fallbacks must be a non-empty list");
        }
        List<TagRule> rules = new ArrayList<>();
        for (Object item : items) {
            Map<String, Object> rule = ContractJson.asObject(item);
            List<String> tags = parseStringList(rule.get("tags"), "tag fallback tags");
            BiomeCategory category = parseCategory(ContractJson.asString(rule.get("category"), ""));
            if (category == BiomeCategory.UNKNOWN) {
                throw new IllegalArgumentException("tag fallback category is invalid");
            }
            rules.add(new TagRule(tags, category));
        }
        return List.copyOf(rules);
    }

    private static List<String> parseStringList(Object raw, String label) {
        List<Object> items = ContractJson.asArray(raw);
        if (items.isEmpty()) {
            throw new IllegalArgumentException(label + " must be a non-empty list");
        }
        List<String> cleaned = new ArrayList<>();
        for (Object item : items) {
            if (!(item instanceof String text)) {
                throw new IllegalArgumentException(label + " must be strings");
            }
            String sanitized = sanitizeId(text);
            if (sanitized.isEmpty()) {
                throw new IllegalArgumentException(label + " contains an invalid value");
            }
            cleaned.add(sanitized);
        }
        return List.copyOf(cleaned);
    }

    private static BiomeCategory parseCategory(String raw) {
        if (raw == null || raw.isBlank()) {
            return BiomeCategory.UNKNOWN;
        }
        try {
            BiomeCategory category = BiomeCategory.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            if (category == BiomeCategory.UNKNOWN) {
                return BiomeCategory.UNKNOWN;
            }
            return category;
        } catch (IllegalArgumentException ex) {
            return BiomeCategory.UNKNOWN;
        }
    }

    private static BiomeCategory categoryFromTokenFallbacks(String key, List<TokenRule> rules) {
        if (key == null || key.isEmpty()) {
            return BiomeCategory.UNKNOWN;
        }
        for (TokenRule rule : rules) {
            for (String token : rule.tokens) {
                if ("exact".equals(rule.match) && key.equals(token)) {
                    return rule.category;
                }
                if ("contains".equals(rule.match) && key.contains(token)) {
                    return rule.category;
                }
                if ("token".equals(rule.match) && containsToken(key, token)) {
                    return rule.category;
                }
            }
        }
        return BiomeCategory.UNKNOWN;
    }

    private static BiomeCategory categoryFromTagFallbacks(Set<String> tags, List<TagRule> rules) {
        if (tags == null || tags.isEmpty()) {
            return BiomeCategory.UNKNOWN;
        }
        for (TagRule rule : rules) {
            if (hasAny(tags, rule.tags)) {
                return rule.category;
            }
        }
        return BiomeCategory.UNKNOWN;
    }

    private static boolean hasAny(Set<String> tags, List<String> keys) {
        for (String tag : tags) {
            String sanitized = sanitizeId(tag);
            if (keys.contains(sanitized)) {
                return true;
            }
        }
        return false;
    }

    static boolean containsToken(String key, String token) {
        return key.equals(token)
                || key.startsWith(token + "_")
                || key.endsWith("_" + token)
                || key.contains("_" + token + "_");
    }

    static String sanitizeId(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String folded = AsciiText.lower(raw.trim());
        int colon = folded.lastIndexOf(':');
        String path = colon >= 0 ? folded.substring(colon + 1) : folded;
        StringBuilder out = new StringBuilder(path.length());
        for (int i = 0; i < path.length(); i++) {
            char ch = path.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '_') {
                out.append(ch);
            }
        }
        return out.toString();
    }

    record Table(
            Map<String, BiomeCategory> exactIds,
            List<TokenRule> tokenFallbacks,
            List<TagRule> tagFallbacks) {
    }

    record TokenRule(String match, List<String> tokens, BiomeCategory category) {
    }

    record TagRule(List<String> tags, BiomeCategory category) {
    }
}
