package com.kerkfleet.aimbientmusic.domain.models;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
/**
 * Enumeration of biome categories for music selection.
 * 
 * These categories group similar biomes together to simplify
 * music selection logic and reduce the complexity of configuration.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public enum BiomeCategory {

    /**
     * Forests and other temperate woodland.
     */
    FOREST("forest"),

    /**
     * Jungles and other dense tropical vegetation.
     */
    JUNGLE("jungle"),

    /**
     * Plains, meadows, and other open grasslands.
     */
    PLAINS("plains"),

    /**
     * Savannas. Kept apart from deserts even when a savanna is also hot or dry.
     */
    SAVANNA("savanna"),

    /**
     * Deserts, badlands, and other arid regions.
     */
    DESERT("desert"),

    /**
     * Tundra, ice plains, and other frozen areas.
     */
    FROZEN("frozen"),

    /**
     * Mountains, hills, and elevated terrain.
     */
    MOUNTAIN("mountain"),

    /**
     * Oceans, rivers, and other water bodies.
     */
    WATER("water"),

    /**
     * Swamps, marshes, and wetland areas.
     */
    SWAMP("swamp"),

    /**
     * Underground caves, caverns, and tunnels.
     */
    UNDERGROUND("underground"),

    /**
     * The Nether dimension.
     */
    NETHER("nether"),

    /**
     * The End dimension.
     */
    END("end"),

    /**
     * Unknown or unclassified biomes.
     */
    UNKNOWN("unknown");

    private final String configKey;

    BiomeCategory(String configKey) {
        this.configKey = configKey;
    }

    /**
     * Gets the configuration key for this biome category.
     * 
     * @return the config key used in YAML files
     */
    public String getConfigKey() {
        return configKey;
    }

    /**
     * Gets a biome category by its configuration key.
     * 
     * @param configKey the configuration key
     * @return the matching biome category, or UNKNOWN if not found
     */
    public static BiomeCategory fromConfigKey(String configKey) {
        if (configKey == null) {
            return UNKNOWN;
        }

        for (BiomeCategory category : values()) {
            if (AsciiText.equalsIgnoreCase(category.configKey, configKey.trim())) {
                return category;
            }
        }

        return UNKNOWN;
    }

    /**
     * Checks if this biome category is suitable for ambient music.
     * 
     * @return true if this biome typically supports ambient music
     */
    public boolean isAmbientFriendly() {
        return this != NETHER && this != END && this != UNKNOWN;
    }

    /**
     * Checks if this biome category is typically dangerous.
     * 
     * @return true if this biome often contains hostile mobs
     */
    public boolean isDangerous() {
        return this == NETHER || this == END || this == UNDERGROUND;
    }
}
