package com.kerkfleet.aimbientmusic.prompt;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.contract.v1.BiomeCategoryTable;
import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.CustomBiomeTagMapping;

/**
 * Fixed BYOK prompt phrases and the biome fallback ladder.
 *
 * Placeholder words are never returned. {@link BiomeCategory#UNKNOWN} is never
 * used as a phrase.
 */
final class PromptVocabulary {

    private static final Logger LOGGER = LogManager.getLogger(PromptVocabulary.class);

    static final Map<String, String> DIMENSIONS = Map.of(
            "overworld", "overworld landscape",
            "the_nether", "nether caverns",
            "nether", "nether caverns",
            "the_end", "end void",
            "end", "end void");

    static final Map<String, String> BIOMES = Map.ofEntries(
            Map.entry("badlands", "eroded badlands"),
            Map.entry("bamboo_jungle", "bamboo jungle"),
            Map.entry("beach", "sandy beach"),
            Map.entry("birch_forest", "birch woodland"),
            Map.entry("cherry_grove", "cherry grove"),
            Map.entry("cold_ocean", "cold ocean"),
            Map.entry("dark_forest", "dark woodland"),
            Map.entry("deep_cold_ocean", "deep cold ocean"),
            Map.entry("deep_dark", "deep dark cavern"),
            Map.entry("deep_frozen_ocean", "deep frozen ocean"),
            Map.entry("deep_lukewarm_ocean", "deep lukewarm ocean"),
            Map.entry("deep_ocean", "deep ocean"),
            Map.entry("desert", "arid desert"),
            Map.entry("dripstone_caves", "dripstone caves"),
            Map.entry("eroded_badlands", "eroded badlands"),
            Map.entry("flower_forest", "flower forest"),
            Map.entry("forest", "temperate forest"),
            Map.entry("frozen_ocean", "frozen ocean"),
            Map.entry("frozen_peaks", "frozen peaks"),
            Map.entry("frozen_river", "frozen river"),
            Map.entry("grove", "snowy grove"),
            Map.entry("ice_spikes", "ice spikes"),
            Map.entry("jagged_peaks", "jagged peaks"),
            Map.entry("jungle", "dense jungle"),
            Map.entry("lukewarm_ocean", "lukewarm ocean"),
            Map.entry("lush_caves", "lush caves"),
            Map.entry("mangrove_swamp", "mangrove swamp"),
            Map.entry("meadow", "flower meadow"),
            Map.entry("mountains", "high mountains"),
            Map.entry("mushroom_fields", "mushroom fields"),
            Map.entry("ocean", "open ocean"),
            Map.entry("old_growth_birch_forest", "old growth birch forest"),
            Map.entry("old_growth_pine_taiga", "old growth pine taiga"),
            Map.entry("old_growth_spruce_taiga", "old growth spruce taiga"),
            Map.entry("plains", "open plains"),
            Map.entry("river", "flowing river"),
            Map.entry("savanna", "savanna grassland"),
            Map.entry("savanna_plateau", "savanna plateau"),
            Map.entry("snowy_beach", "snowy beach"),
            Map.entry("snowy_plains", "snowy plains"),
            Map.entry("snowy_slopes", "snowy slopes"),
            Map.entry("snowy_taiga", "snowy taiga"),
            Map.entry("sparse_jungle", "sparse jungle"),
            Map.entry("stony_peaks", "stony peaks"),
            Map.entry("stony_shore", "stony shore"),
            Map.entry("sunflower_plains", "sunflower plains"),
            Map.entry("swamp", "misty swamp"),
            Map.entry("taiga", "taiga pines"),
            Map.entry("warm_ocean", "warm ocean"),
            Map.entry("windswept_forest", "windswept forest"),
            Map.entry("windswept_gravelly_hills", "windswept gravelly hills"),
            Map.entry("windswept_hills", "windswept hills"),
            Map.entry("windswept_savanna", "windswept savanna"),
            Map.entry("wooded_badlands", "wooded badlands"),
            Map.entry("nether_wastes", "nether wastes"),
            Map.entry("soul_sand_valley", "soul sand valley"),
            Map.entry("crimson_forest", "crimson forest"),
            Map.entry("warped_forest", "warped forest"),
            Map.entry("basalt_deltas", "basalt deltas"),
            Map.entry("end_barrens", "end barrens"),
            Map.entry("end_highlands", "end highlands"),
            Map.entry("end_midlands", "end midlands"),
            Map.entry("small_end_islands", "end islands"),
            Map.entry("the_end", "end void"),
            Map.entry("the_void", "silent void"));

    static final Map<String, String> BIOME_TAGS = Map.ofEntries(
            Map.entry("forest", "forest"),
            Map.entry("ocean", "ocean"),
            Map.entry("river", "river"),
            Map.entry("mountain", "mountain"),
            Map.entry("beach", "beach"),
            Map.entry("desert", "desert"),
            Map.entry("jungle", "jungle"),
            Map.entry("taiga", "taiga"),
            Map.entry("savanna", "savanna"),
            Map.entry("swamp", "swamp"),
            Map.entry("nether", "nether"),
            Map.entry("end", "end"),
            Map.entry("overworld", "overworld"),
            Map.entry("is_overworld", "overworld"),
            Map.entry("is_nether", "nether"),
            Map.entry("is_end", "end"),
            Map.entry("is_forest", "forest"),
            Map.entry("is_ocean", "ocean"),
            Map.entry("is_deep_ocean", "deep ocean"),
            Map.entry("is_shallow_ocean", "shallow ocean"),
            Map.entry("is_mountain", "mountain"),
            Map.entry("is_mountain_peak", "mountain peak"),
            Map.entry("is_mountain_slope", "mountain slope"),
            Map.entry("is_peak", "mountain peak"),
            Map.entry("is_hill", "hills"),
            Map.entry("is_beach", "beach"),
            Map.entry("is_river", "river"),
            Map.entry("is_taiga", "taiga"),
            Map.entry("is_jungle", "jungle"),
            Map.entry("is_savanna", "savanna"),
            Map.entry("is_badlands", "badlands"),
            Map.entry("is_plains", "plains"),
            Map.entry("is_meadow", "meadow"),
            Map.entry("is_desert", "desert"),
            Map.entry("is_swamp", "swamp"),
            Map.entry("is_snowy", "snowy"),
            Map.entry("snowy", "snowy"),
            Map.entry("is_cave", "cave"),
            Map.entry("is_underground", "underground"),
            Map.entry("is_hot", "heated frame drums"),
            Map.entry("is_hot_overworld", "heated frame drums"),
            Map.entry("is_hot_nether", "hot nether"),
            Map.entry("is_cold", "icy glass tones"),
            Map.entry("is_cold_overworld", "icy glass tones"),
            Map.entry("is_cold_end", "cold end"),
            Map.entry("is_sparse", "sparse woodland"),
            Map.entry("is_dense", "dense vegetation"),
            Map.entry("is_wet", "damp bowed strings"),
            Map.entry("is_wet_overworld", "damp bowed strings"),
            Map.entry("is_dry", "dry plucked strings"),
            Map.entry("is_dry_overworld", "dry plucked strings"),
            Map.entry("is_dry_nether", "dry nether"),
            Map.entry("is_dry_end", "dry end"),
            Map.entry("is_coniferous", "coniferous forest"),
            Map.entry("is_birch", "birch woodland"),
            Map.entry("is_spooky", "spooky woodland"),
            Map.entry("is_dead", "dead woodland"),
            Map.entry("is_lush", "lush vegetation"),
            Map.entry("is_mushroom", "mushroom fields"),
            Map.entry("is_magical", "magical grove"),
            Map.entry("is_rare", "rare biome"),
            Map.entry("is_plateau", "plateau"),
            Map.entry("is_sandy", "sparse oud tones"),
            Map.entry("is_wasteland", "wasteland"),
            Map.entry("is_water", "water"),
            Map.entry("is_floral", "floral meadow"),
            Map.entry("is_windswept", "windswept hills"),
            Map.entry("is_frozen", "frozen celesta tones"),
            Map.entry("is_slope", "mountain slope"));

    static final List<String> TAG_SIGNAL_ORDER = List.of(
            "is_cave",
            "is_underground",
            "is_deep_ocean",
            "is_ocean",
            "is_shallow_ocean",
            "is_river",
            "is_beach",
            "is_mountain_peak",
            "is_peak",
            "is_mountain",
            "is_mountain_slope",
            "is_slope",
            "is_hill",
            "is_windswept",
            "is_forest",
            "forest",
            "is_jungle",
            "jungle",
            "is_taiga",
            "taiga",
            "is_coniferous",
            "is_birch",
            "is_plains",
            "is_meadow",
            "is_floral",
            "is_savanna",
            "savanna",
            "is_desert",
            "desert",
            "is_badlands",
            "is_swamp",
            "swamp",
            "is_mushroom",
            "is_snowy",
            "snowy",
            "is_frozen",
            "is_sandy",
            "is_lush",
            "is_dense",
            "is_sparse",
            "is_spooky",
            "is_dead",
            "is_magical",
            "is_wasteland",
            "is_water",
            "is_wet",
            "is_wet_overworld",
            "is_dry",
            "is_dry_overworld",
            "is_hot",
            "is_hot_overworld",
            "is_cold",
            "is_cold_overworld",
            "is_plateau",
            "is_rare",
            "mountain",
            "ocean",
            "river",
            "beach",
            "is_nether",
            "nether",
            "is_end",
            "end",
            "is_overworld",
            "overworld",
            "is_hot_nether",
            "is_dry_nether",
            "is_cold_end",
            "is_dry_end");

    static final Map<String, String> ACTIVITIES = Map.ofEntries(
            Map.entry("exploring", "exploring"),
            Map.entry("building", "building"),
            Map.entry("mining", "mining"),
            Map.entry("swimming", "swimming"),
            Map.entry("riding", "riding"),
            Map.entry("flying", "flying"),
            Map.entry("gliding", "gliding"),
            Map.entry("combat", "combat"),
            Map.entry("idle", "idle rest"),
            Map.entry("sailing", "sailing"),
            Map.entry("fishing", "fishing"),
            Map.entry("sleeping", "sleeping"));

    static final Map<String, String> STRUCTURES = Map.ofEntries(
            Map.entry("village", "village"),
            Map.entry("mineshaft", "mineshaft"),
            Map.entry("stronghold", "stronghold"),
            Map.entry("monument", "ocean monument"),
            Map.entry("mansion", "woodland mansion"),
            Map.entry("pillager_outpost", "pillager outpost"),
            Map.entry("desert_pyramid", "desert pyramid"),
            Map.entry("jungle_pyramid", "jungle temple"),
            Map.entry("igloo", "igloo"),
            Map.entry("shipwreck", "shipwreck"),
            Map.entry("ruined_portal", "ruined portal"),
            Map.entry("ancient_city", "ancient city"),
            Map.entry("trail_ruins", "trail ruins"),
            Map.entry("fortress", "nether fortress"),
            Map.entry("bastion_remnant", "bastion remnant"),
            Map.entry("end_city", "end city"));

    static final String NEAR_SETTLEMENT_CUE = "near a village";
    static final String RAID_ACTIVE_CUE = "pillager raid";
    static final String IN_DANGER_CUE = "tense, in danger";
    static final Map<String, String> DANGER_REASON_CUES = Map.of(
            "low_health", "low health",
            "drowning", "drowning",
            "on_fire", "on fire",
            "freezing", "freezing");
    static final Map<Integer, String> MOON_PHASE_CUES = Map.of(
            0, "full moon",
            1, "waning gibbous moon",
            2, "last quarter moon",
            3, "waning crescent moon",
            4, "new moon");

    static final Map<BiomeCategory, String> CATEGORY_PHRASES = Map.ofEntries(
            Map.entry(BiomeCategory.FOREST, "forest"),
            Map.entry(BiomeCategory.JUNGLE, "jungle"),
            Map.entry(BiomeCategory.PLAINS, "plains"),
            Map.entry(BiomeCategory.SAVANNA, "savanna"),
            Map.entry(BiomeCategory.DESERT, "desert"),
            Map.entry(BiomeCategory.FROZEN, "frozen landscape"),
            Map.entry(BiomeCategory.MOUNTAIN, "mountain"),
            Map.entry(BiomeCategory.WATER, "water"),
            Map.entry(BiomeCategory.SWAMP, "swamp"),
            Map.entry(BiomeCategory.UNDERGROUND, "underground"),
            Map.entry(BiomeCategory.NETHER, "nether"),
            Map.entry(BiomeCategory.END, "end"));

    private PromptVocabulary() {
    }

    static boolean leaksPlaceholder(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        String folded = AsciiText.lower(text);
        return folded.contains("unknown") || folded.contains("unspecified");
    }

    static String safe(String phrase) {
        if (phrase == null || phrase.isBlank() || leaksPlaceholder(phrase)) {
            return "";
        }
        return phrase;
    }

    static String knownOrHumanized(Map<String, String> table, String raw) {
        String key = ContextPromptBuilder.sanitizeId(raw);
        if (key.isEmpty()) {
            return "";
        }
        String mapped = table.get(key);
        if (mapped != null) {
            return safe(mapped);
        }
        return humanize(key);
    }

    static String humanize(String sanitizedKey) {
        if (sanitizedKey == null || sanitizedKey.isEmpty()) {
            return "";
        }
        return safe(sanitizedKey.replace('_', ' ').trim());
    }

    static String exactBiome(String biomeId) {
        String key = ContextPromptBuilder.sanitizeId(biomeId);
        if (key.isEmpty()) {
            return "";
        }
        return safe(BIOMES.get(key));
    }

    static String highestSignalTagPhrase(Set<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return "";
        }
        for (String signal : TAG_SIGNAL_ORDER) {
            for (String tag : tags) {
                if (signal.equals(ContextPromptBuilder.sanitizeId(tag))) {
                    String phrase = safe(BIOME_TAGS.get(signal));
                    if (!phrase.isEmpty()) {
                        return phrase;
                    }
                }
            }
        }
        return "";
    }

    static String categoryPhrase(String biomeId, Set<String> tags) {
        BiomeCategory category = categoryOf(biomeId, tags);
        if (category == null || category == BiomeCategory.UNKNOWN) {
            return "";
        }
        return safe(CATEGORY_PHRASES.get(category));
    }

    static BiomeCategory categoryOf(String biomeId, Set<String> tags) {
        BiomeCategory fromCustom = CustomBiomeTagMapping.current().categoryOf(tags);
        if (fromCustom != BiomeCategory.UNKNOWN) {
            logChoice(biomeId, fromCustom, true);
            return fromCustom;
        }
        BiomeCategory fromTable = BiomeCategoryTable.categoryOf(biomeId, tags);
        logChoice(biomeId, fromTable, false);
        return fromTable;
    }

    private static void logChoice(String biomeId, BiomeCategory category, boolean custom) {
        if (!CustomBiomeTagMapping.debugLogging()) {
            return;
        }
        LOGGER.debug(
                "Biome category {} for {} from {} rule",
                category,
                biomeId,
                custom ? "custom" : "built-in");
    }

    static String biomePhrase(String biomeId, Set<String> tags, String dimensionPhrase) {
        String exact = exactBiome(biomeId);
        if (!exact.isEmpty()) {
            return exact;
        }
        String tag = highestSignalTagPhrase(tags);
        if (!tag.isEmpty()) {
            return tag;
        }
        String category = categoryPhrase(biomeId, tags);
        if (!category.isEmpty()) {
            return category;
        }
        return safe(dimensionPhrase);
    }
}
