package com.kerkfleet.aimbientmusic.configuration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.CustomBiomeTagMapping;

/**
 * Loads the ten {@code biome_categorization.*_tags} lists as extra custom
 * mappings. Previous bundled default entries are dropped so upgrades keep
 * built-in matching.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class CustomBiomeTags {

    private static final Logger LOGGER = LogManager.getLogger(CustomBiomeTags.class);

    private static final List<ListSpec> LISTS = List.of(
            new ListSpec(
                    MusicConfigDefaults.BiomeCategorization.CAVE_TAGS,
                    BiomeCategory.UNDERGROUND,
                    Set.of("forge:is_cave")),
            new ListSpec(
                    MusicConfigDefaults.BiomeCategorization.SAVANNA_TAGS,
                    BiomeCategory.SAVANNA,
                    Set.of("minecraft:is_savanna", "forge:is_savanna")),
            new ListSpec(
                    MusicConfigDefaults.BiomeCategorization.JUNGLE_TAGS,
                    BiomeCategory.JUNGLE,
                    Set.of("minecraft:is_jungle", "forge:is_jungle", "forge:is_dense", "forge:is_lush")),
            new ListSpec(
                    MusicConfigDefaults.BiomeCategorization.SWAMP_TAGS,
                    BiomeCategory.SWAMP,
                    Set.of("minecraft:is_swamp", "forge:is_swamp", "forge:is_wet", "forge:is_magical")),
            new ListSpec(
                    MusicConfigDefaults.BiomeCategorization.FOREST_TAGS,
                    BiomeCategory.FOREST,
                    Set.of(
                            "minecraft:is_forest",
                            "forge:is_forest",
                            "forge:is_coniferous",
                            "forge:is_birch")),
            new ListSpec(
                    MusicConfigDefaults.BiomeCategorization.MOUNTAIN_TAGS,
                    BiomeCategory.MOUNTAIN,
                    Set.of(
                            "minecraft:is_mountain",
                            "forge:is_mountain",
                            "minecraft:is_peak",
                            "forge:is_peak",
                            "minecraft:is_windswept",
                            "forge:is_windswept")),
            new ListSpec(
                    MusicConfigDefaults.BiomeCategorization.DESERT_TAGS,
                    BiomeCategory.DESERT,
                    Set.of(
                            "minecraft:is_desert",
                            "forge:is_desert",
                            "forge:is_dry",
                            "forge:is_hot",
                            "minecraft:is_badlands",
                            "forge:is_badlands")),
            new ListSpec(
                    MusicConfigDefaults.BiomeCategorization.FROZEN_TAGS,
                    BiomeCategory.FROZEN,
                    Set.of(
                            "minecraft:is_taiga",
                            "minecraft:is_snowy",
                            "forge:is_cold",
                            "forge:is_snowy",
                            "minecraft:is_frozen",
                            "forge:is_frozen")),
            new ListSpec(
                    MusicConfigDefaults.BiomeCategorization.WATER_TAGS,
                    BiomeCategory.WATER,
                    Set.of(
                            "minecraft:is_ocean",
                            "minecraft:is_deep_ocean",
                            "minecraft:is_river",
                            "forge:is_water",
                            "forge:is_wet")),
            new ListSpec(
                    MusicConfigDefaults.BiomeCategorization.PLAINS_TAGS,
                    BiomeCategory.PLAINS,
                    Set.of(
                            "minecraft:is_plains",
                            "forge:is_plains",
                            "minecraft:is_meadow",
                            "forge:is_meadow",
                            "minecraft:is_sparse")));

    private CustomBiomeTags() {
    }

    /**
     * Reads, normalizes, and installs the custom tag mapping.
     *
     * @param config configuration manager, may be null
     * @return installed mapping
     */
    public static CustomBiomeTagMapping load(IConfigurationManager config) {
        if (config == null) {
            CustomBiomeTagMapping.reset();
            return CustomBiomeTagMapping.current();
        }
        Map<BiomeCategory, List<String>> lists = new LinkedHashMap<>();
        Map<String, Object> rewritten = new LinkedHashMap<>();
        boolean invalid = false;
        for (ListSpec spec : LISTS) {
            Object raw = readRaw(config, spec.path.getPath());
            NormalizeResult normalized = normalizeList(raw, spec.legacyDefaults);
            invalid = invalid || normalized.invalid;
            lists.put(spec.category, normalized.kept);
            if (normalized.changed) {
                rewritten.put(spec.path.getPath(), normalized.kept);
            }
        }
        if (invalid) {
            LOGGER.warn("Skipped invalid biome_categorization custom tag entries");
        }
        if (!rewritten.isEmpty() && config instanceof YamlConfigurationManager yaml) {
            yaml.replaceLoadedValues(rewritten);
        }
        boolean debug = DebugLogFlags.componentEnabled(
                config, MusicConfigDefaults.Debug.LOG_CONTEXT_GATHERING);
        CustomBiomeTagMapping mapping = CustomBiomeTagMapping.of(lists);
        CustomBiomeTagMapping.install(mapping, debug);
        return mapping;
    }

    /**
     * Previous bundled default entries for one list, used to drop unused copies.
     *
     * @param path YAML path
     * @return legacy default tags
     */
    static Set<String> legacyDefaults(String path) {
        for (ListSpec spec : LISTS) {
            if (spec.path.getPath().equals(path)) {
                return spec.legacyDefaults;
            }
        }
        return Set.of();
    }

    static NormalizeResult normalizeList(Object raw, Set<String> legacyDefaults) {
        List<String> kept = new ArrayList<>();
        boolean invalid = false;
        boolean changed = false;
        if (raw == null) {
            return new NormalizeResult(List.of(), false, false);
        }
        if (!(raw instanceof List<?> items)) {
            return new NormalizeResult(List.of(), true, true);
        }
        for (Object item : items) {
            if (!(item instanceof String text)) {
                invalid = true;
                changed = true;
                continue;
            }
            String normalized = CustomBiomeTagMapping.normalizeTag(text);
            if (normalized.isEmpty()) {
                invalid = true;
                changed = true;
                continue;
            }
            if (legacyDefaults.contains(normalized)) {
                changed = true;
                continue;
            }
            if (!kept.contains(normalized)) {
                kept.add(normalized);
            }
            if (!normalized.equals(text)) {
                changed = true;
            }
        }
        if (kept.size() != items.size()) {
            changed = true;
        }
        return new NormalizeResult(List.copyOf(kept), invalid, changed);
    }

    private static Object readRaw(IConfigurationManager config, String path) {
        try {
            if (config instanceof YamlConfigurationManager yaml) {
                if (!yaml.hasLoadedPath(path) && !yaml.hasConfig(ConfigPath.of(path, Object.class))) {
                    return List.of();
                }
                return yaml.rawValue(path);
            }
            if (config.getSource() != null) {
                return config.getSource().getValue(ConfigPath.of(path, Object.class));
            }
            return config.getConfig(ConfigPath.of(path, Object.class));
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not read {}: {}", path, failure.getMessage());
            return List.of();
        }
    }

    record ListSpec(
            ConfigPath<List<String>> path, BiomeCategory category, Set<String> legacyDefaults) {
    }

    record NormalizeResult(List<String> kept, boolean invalid, boolean changed) {
    }
}
