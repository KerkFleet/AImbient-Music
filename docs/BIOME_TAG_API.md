# Biome Tag API Usage - Minecraft 1.20.1 Forge

## Overview

This document explains how to properly retrieve biome tags in Minecraft 1.20.1 using the Forge API. The implementation is located in `MinecraftGameStateGatherer.java` and provides dynamic, non-hardcoded access to all tags associated with a biome.

## Key Changes in 1.20.1

In Minecraft 1.20.1, the biome tag system was updated to use the `Holder<Biome>` pattern. This provides a more robust and dynamic way to access biome tags without hardcoding specific tag checks.

## Implementation

### Core Method: `getBiomeTags(Biome biome)`

```java
private Set<String> getBiomeTags(Biome biome) {
    try {
        // Get the biome holder from the level to access tags
        Level level = minecraft.level;
        if (level == null) {
            return Set.of();
        }
        
        BlockPos playerPos = minecraft.player.blockPosition();
        Holder<Biome> biomeHolder = level.getBiome(playerPos);
        
        // Extract all tags associated with this biome
        Set<String> tags = new HashSet<>();
        biomeHolder.tags().forEach(tag -> {
            ResourceLocation tagId = tag.location();
            tags.add(tagId.toString());
        });
        
        LOGGER.debug("Found {} biome tags for biome: {}", tags.size(), tags);
        return tags;
        
    } catch (Exception e) {
        LOGGER.debug("Error getting biome tags: {}", e.getMessage());
        return Set.of();
    }
}
```

### Key Components

1. **Holder<Biome>**: The new way to access biome data and its associated tags
2. **biomeHolder.tags()**: Returns a stream of all `TagKey<Biome>` objects associated with the biome
3. **tag.location()**: Converts the tag key to a `ResourceLocation` for string representation

### Biome ID Retrieval

The biome ID is also retrieved using the same `Holder<Biome>` approach:

```java
private String getBiomeId(Biome biome) {
    try {
        Level level = minecraft.level;
        if (level == null) {
            return "unknown";
        }
        
        BlockPos playerPos = minecraft.player.blockPosition();
        Holder<Biome> biomeHolder = level.getBiome(playerPos);
        
        // Get the registry key for this biome
        return biomeHolder.unwrapKey()
            .map(key -> key.location().toString())
            .orElse("unknown_biome");
            
    } catch (Exception e) {
        LOGGER.debug("Error getting biome ID: {}", e.getMessage());
        return "unknown";
    }
}
```

## Usage Examples

### Common Biome Tags

The system will automatically detect tags like:
- `minecraft:is_overworld`
- `minecraft:is_nether`
- `minecraft:is_end`
- `minecraft:is_forest`
- `minecraft:is_plains`
- `minecraft:is_desert`
- `minecraft:has_village_plains`
- `minecraft:has_stronghold`
- And many more...

### Custom Mod Tags

If other mods add custom biome tags, they will also be automatically detected:
- `modname:custom_tag`
- `modname:special_biome_type`

## Benefits

1. **Dynamic**: No need to hardcode specific tag checks
2. **Comprehensive**: Automatically detects all tags, including from other mods
3. **Future-proof**: Works with any new tags added to biomes
4. **Performance**: Efficient iteration over tags
5. **Error-safe**: Graceful handling of exceptions

## Testing

The implementation includes comprehensive tests in `MinecraftGameStateGathererTest.java` that verify:
- Normal tag retrieval with multiple tags
- Empty tag sets
- Error handling scenarios
- Unknown biome keys
- Various biome types

## Integration with AImbient Music

The biome tags are used to make music selection decisions. Built-in matching covers vanilla and common modded biome tags. For example:
- `minecraft:is_nether` → Dark, ominous music
- `minecraft:is_forest` → Nature-themed music
- `minecraft:has_village_plains` → Peaceful, community music

The dynamic nature of this implementation means that:
1. New vanilla biome tags are automatically supported
2. Mod-added biome tags are automatically detected
3. No code changes are needed when new biomes or tags are added

### Custom biome tags

Modpack authors can add extra namespaced tags in `config/aimbient-music.yml` under `music_system.algorithm.biome_categorization`. Defaults are empty lists. These lists only add mappings; they do not remove built-in matching.

- `music_system.algorithm.biome_categorization.forest_tags` → forest
- `music_system.algorithm.biome_categorization.plains_tags` → plains
- `music_system.algorithm.biome_categorization.mountain_tags` → mountain
- `music_system.algorithm.biome_categorization.desert_tags` → desert
- `music_system.algorithm.biome_categorization.jungle_tags` → jungle
- `music_system.algorithm.biome_categorization.savanna_tags` → savanna
- `music_system.algorithm.biome_categorization.water_tags` → water
- `music_system.algorithm.biome_categorization.frozen_tags` → frozen
- `music_system.algorithm.biome_categorization.swamp_tags` → swamp
- `music_system.algorithm.biome_categorization.cave_tags` → underground

Entries look like `"mymod:is_crystal"`. A leading `#` is optional. Matching is case-insensitive against the full namespaced tag. Invalid entries are skipped. Custom tags are checked before built-in matching. If several lists match, `cave_tags` wins, then `savanna_tags`, `jungle_tags`, `swamp_tags`, `forest_tags`, `mountain_tags`, `desert_tags`, `frozen_tags`, `water_tags`, and `plains_tags`. Edits apply on the next world join.

## Error Handling

The implementation includes robust error handling:
- Returns empty set if level is null
- Returns empty set if biome access fails
- Logs debug information for troubleshooting
- Never throws exceptions that would crash the mod

## Performance Considerations

- Tag retrieval is done once per state gathering cycle
- Results are cached in the game state
- Minimal memory allocation (reuses HashSet)
- Efficient iteration over tag collection

## Future Enhancements

Potential improvements could include:
1. Caching biome tag results per biome type
2. Pre-filtering tags based on music relevance
3. Adding tag priority/weighting system
