package com.kerkfleet.aimbientmusic.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.client.gather.EntityTickTimes;
import com.kerkfleet.aimbientmusic.client.gather.NearbyStructureScan;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.foundation.gamestate.GameStateGathererMetadata;
import com.kerkfleet.aimbientmusic.foundation.gamestate.GameStateGatheringException;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameStateGatherer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Minecraft-specific implementation of raw game state gathering.
 * 
 * This simplified implementation focuses ONLY on gathering raw game state
 * data without any interpretation or domain logic. All interpretation
 * is handled by Strategy Layer components.
 * 
 * This gatherer collects:
 * - Basic numeric values (Y-level, light level, mob counts, etc.)
 * - Boolean flags (flying, sneaking, raining, etc.)
 * - String identifiers (biome ID, dimension ID, item IDs)
 * - Collections (biome tags, nearby structures, boss entities)
 * 
 * NO interpretation logic:
 * - No "height bands" (just Y-level)
 * - No "biome categories" (just biome ID and tags)
 * - No "combat status" (just mob counts and damage timings)
 * - No "activity detection" (just movement flags)
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class MinecraftGameStateGatherer implements IGameStateGatherer {

    private static final Logger LOGGER = LogManager.getLogger(MinecraftGameStateGatherer.class);

    // Detection radius for mobs. Structure samples use a small loaded-chunk neighborhood.
    private static final double MOB_DETECTION_RADIUS = 32.0;

    // Minecraft instance for accessing game state
    private final Minecraft minecraft;

    // Configuration manager for accessing configurable radii
    private final IConfigurationManager configManager;

    // State caching
    private IGameState lastState;
    private long lastStateTimestamp;

    /**
     * Creates a new MinecraftGameStateGatherer.
     * 
     * @param minecraft     Minecraft instance for accessing game state
     * @param configManager configuration manager for accessing configurable radii
     */
    public MinecraftGameStateGatherer(Minecraft minecraft, IConfigurationManager configManager) {
        this.minecraft = Objects.requireNonNull(minecraft, "minecraft cannot be null");
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
    }

    @Override
    public IGameState gatherState() {
        LOGGER.debug("Gathering Minecraft raw game state");

        try {
            LocalPlayer player = minecraft.player;
            Level level = minecraft.level;

            if (player == null || level == null) {
                throw new GameStateGatheringException("Player or level is null, cannot gather state");
            }

            // Create implementation of IGameState with raw game data
            IGameState state = new MinecraftGameState(player, level, System.currentTimeMillis(), configManager);

            // Update cache
            lastState = state;
            lastStateTimestamp = System.currentTimeMillis();

            return state;

        } catch (Exception e) {
            LOGGER.error("Error gathering Minecraft state: {}", e.getMessage(), e);
            if (e instanceof GameStateGatheringException) {
                throw e;
            }
            throw new GameStateGatheringException("Failed to gather state", e);
        }
    }

    @Override
    public boolean isStateAvailable() {
        return minecraft != null &&
                minecraft.player != null &&
                minecraft.level != null;
    }

    @Override
    public IGameState getLastState() {
        return lastState;
    }

    @Override
    public long getLastStateTimestamp() {
        return lastStateTimestamp;
    }

    @Override
    public void invalidateCache() {
        lastState = null;
        lastStateTimestamp = 0;
    }

    @Override
    public GameStateGathererMetadata getMetadata() {
        Set<String> supportedProperties = Set.of(
                "gameTime", "timestamp", "yLevel", "xPosition", "zPosition", "lightLevel",
                "seaLevel", "canSeeSky", "biomeId", "biomeTags", "biomeTemperature",
                "dimensionId", "hasCeiling", "isRaining", "isThundering", "rainLevel",
                "health", "maxHealth", "timeSinceLastDamage", "timeSinceLastAttack",
                "isSneaking", "isSprinting", "isSwimming", "isFlying", "isRiding",
                "movementSpeed", "mainHandItem", "offHandItem", "armorItems",
                "nearbyHostileMobCount", "nearbyPassiveMobCount", "mobsTargetingPlayer",
                "nearbyBossEntities", "distanceToNearestHostile", "nearbyStructures",
                "distanceToNearestStructure");

        return GameStateGathererMetadata.builder()
                .withName("MinecraftGameStateGatherer")
                .withDescription("Minecraft-specific raw game state gatherer")
                .withSupportedProperties(supportedProperties)
                .withSupportsCaching(true)
                .withCacheDurationMs(1000) // 1 second
                .withSupportsAsync(false)
                .withPriority(10)
                .build();
    }

    /**
     * Raw implementation of IGameState using Minecraft data.
     * 
     * This implementation provides ONLY raw game data without any
     * interpretation or domain logic. All values are basic types
     * extracted directly from Minecraft's game state.
     */
    private static class MinecraftGameState implements IGameState {

        // All the raw data fields
        private final long gameTime;
        private final long timestamp;
        private final int yLevel;
        private final double xPosition;
        private final double zPosition;
        private final int lightLevel;
        private final int seaLevel;
        private final boolean canSeeSky;
        private final String biomeId;
        private final Set<String> biomeTags;
        private final float biomeTemperature;
        private final String dimensionId;
        private final boolean hasCeiling;
        private final boolean isRaining;
        private final boolean isThundering;
        private final float rainLevel;
        private final float health;
        private final float maxHealth;
        private final long timeSinceLastDamage;
        private final long timeSinceLastAttack;
        private final boolean isSneaking;
        private final boolean isSprinting;
        private final boolean isSwimming;
        private final boolean isFlying;
        private final boolean isRiding;
        private final double movementSpeed;
        private final String mainHandItem;
        private final String offHandItem;
        private final List<String> armorItems;
        private final int nearbyHostileMobCount;
        private final int nearbyPassiveMobCount;
        private final int mobsTargetingPlayer;
        private final List<String> nearbyBossEntities;
        private final double distanceToNearestHostile;
        private final List<String> nearbyStructures;
        private final double distanceToNearestStructure;
        private final int stateHash;

        public MinecraftGameState(LocalPlayer player, Level level, long timestamp,
                IConfigurationManager configManager) {
            this.timestamp = timestamp;

            BlockPos playerPos = player.blockPosition();

            // === TEMPORAL DATA ===
            this.gameTime = level.getDayTime();

            // === SPATIAL DATA ===
            this.yLevel = playerPos.getY();
            this.xPosition = player.getX();
            this.zPosition = player.getZ();
            this.lightLevel = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, playerPos);
            this.seaLevel = level.getSeaLevel();
            this.canSeeSky = level.canSeeSky(playerPos);

            // === BIOME DATA ===
            Biome biome = level.getBiome(playerPos).value();
            this.biomeId = getBiomeId(level, playerPos);
            this.biomeTags = getBiomeTags(level, playerPos);
            this.biomeTemperature = biome.getBaseTemperature();

            // === DIMENSION DATA ===
            this.dimensionId = level.dimension().location().toString();
            this.hasCeiling = level.dimensionType().hasCeiling();

            // === WEATHER DATA ===
            this.isRaining = level.isRaining();
            this.isThundering = level.isThundering();
            this.rainLevel = level.getRainLevel(1.0f);

            // === PLAYER DATA ===
            this.health = player.getHealth();
            this.maxHealth = player.getMaxHealth();
            this.timeSinceLastDamage = calculateTimeSinceLastDamage(player);
            this.timeSinceLastAttack = calculateTimeSinceLastAttack(player);
            this.isSneaking = player.isCrouching();
            this.isSprinting = player.isSprinting();
            this.isSwimming = player.isSwimming();
            this.isFlying = player.getAbilities().flying;
            this.isRiding = player.isPassenger();
            this.movementSpeed = calculateMovementSpeed(player);

            // === EQUIPMENT DATA ===
            this.mainHandItem = getItemId(player.getMainHandItem());
            this.offHandItem = getItemId(player.getOffhandItem());
            this.armorItems = getArmorItemIds(player);

            // === MOB DATA ===
            var mobData = calculateMobData(player, level, configManager);
            this.nearbyHostileMobCount = mobData.hostileCount;
            this.nearbyPassiveMobCount = mobData.passiveCount;
            this.mobsTargetingPlayer = mobData.targetingCount;
            this.nearbyBossEntities = mobData.bossEntities;
            this.distanceToNearestHostile = mobData.nearestHostileDistance;

            // === STRUCTURE DATA ===
            var structureData = calculateStructureData(player, level);
            this.nearbyStructures = structureData.structures;
            this.distanceToNearestStructure = structureData.nearestDistance;

            // Calculate state hash for efficient comparison
            this.stateHash = calculateStateHash();
        }

        private String getBiomeId(Level level, BlockPos playerPos) {
            try {
                if (level == null) {
                    return "unknown";
                }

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

        private Set<String> getBiomeTags(Level level, BlockPos playerPos) {
            try {
                if (level == null) {
                    return Set.of();
                }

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

        private long calculateTimeSinceLastDamage(LocalPlayer player) {
            try {
                // Hurt timestamps are entity tick counts, not wall-clock millis.
                return EntityTickTimes.millisSince(player.getLastHurtByMobTimestamp(), player.tickCount);
            } catch (Exception e) {
                return -1;
            }
        }

        private long calculateTimeSinceLastAttack(LocalPlayer player) {
            try {
                return EntityTickTimes.millisSince(player.getLastHurtMobTimestamp(), player.tickCount);
            } catch (Exception e) {
                return -1;
            }
        }

        private double calculateMovementSpeed(LocalPlayer player) {
            try {
                return Math.sqrt(
                        player.getDeltaMovement().x * player.getDeltaMovement().x +
                                player.getDeltaMovement().z * player.getDeltaMovement().z);
            } catch (RuntimeException e) {
                return 0.0;
            }
        }

        private String getItemId(ItemStack itemStack) {
            if (itemStack.isEmpty()) {
                return null;
            }
            try {
                Item item = itemStack.getItem();
                ResourceLocation key = ForgeRegistries.ITEMS.getKey(item);
                return key != null ? key.toString() : null;
            } catch (Exception e) {
                return null;
            }
        }

        private List<String> getArmorItemIds(LocalPlayer player) {
            try {
                return player.getInventory().armor.stream()
                        .map(this::getItemId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList());
            } catch (RuntimeException e) {
                return List.of();
            }
        }

        private MobData calculateMobData(LocalPlayer player, Level level, IConfigurationManager configManager) {
            try {
                // Get configurable boss detection radius
                double bossDetectionRadius = configManager.getConfig(
                        MusicConfigDefaults.CombatDetection.BOSS_PROXIMITY_RADIUS_BLOCKS);

                // Use the larger of mob detection radius or boss detection radius for entity
                // search
                double searchRadius = Math.max(MOB_DETECTION_RADIUS, bossDetectionRadius);

                List<Entity> nearbyEntities = level.getEntitiesOfClass(
                        Entity.class,
                        player.getBoundingBox().inflate(searchRadius));

                int hostileCount = 0;
                int passiveCount = 0;
                int targetingCount = 0;
                List<String> bossEntities = new ArrayList<>();
                double nearestHostileDistance = -1;

                for (Entity entity : nearbyEntities) {
                    if (entity instanceof Mob mob) {
                        double distance = entity.distanceTo(player);

                        // Check if it's a boss entity within the configured radius
                        if ((entity instanceof EnderDragon || entity instanceof WitherBoss)
                                && distance <= bossDetectionRadius) {
                            bossEntities.add(entity.getType().toString());
                        }

                        // Count mob types (simplified - would need proper hostile/passive detection)
                        if (mob.getTarget() == player) {
                            targetingCount++;
                            if (nearestHostileDistance < 0 || distance < nearestHostileDistance) {
                                nearestHostileDistance = distance;
                            }
                        }

                        // Basic hostile/passive classification (would need refinement)
                        if (mob.isAggressive()) {
                            hostileCount++;
                        } else {
                            passiveCount++;
                        }
                    }
                }

                return new MobData(hostileCount, passiveCount, targetingCount,
                        bossEntities, nearestHostileDistance);

            } catch (Exception e) {
                LOGGER.debug("Error calculating mob data: {}", e.getMessage());
                return new MobData(0, 0, 0, List.of(), -1);
            }
        }

        private StructureData calculateStructureData(LocalPlayer player, Level level) {
            try {
                BlockPos playerPos = player.blockPosition();
                List<NearbyStructureScan.Sighting> sightings = new ArrayList<>();
                int originChunkX = playerPos.getX() >> 4;
                int originChunkZ = playerPos.getZ() >> 4;
                int radius = NearbyStructureScan.CHUNK_RADIUS;

                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        collectStructureSightings(level, playerPos, originChunkX + dx, originChunkZ + dz, sightings);
                    }
                }

                List<String> nearbyStructures = NearbyStructureScan.nearestFirst(sightings);
                double nearestDistance = -1;
                for (NearbyStructureScan.Sighting sighting : sightings) {
                    if (nearestDistance < 0 || sighting.distance() < nearestDistance) {
                        nearestDistance = sighting.distance();
                    }
                }
                return new StructureData(nearbyStructures, nearestDistance);

            } catch (Exception e) {
                LOGGER.debug("Error calculating structure data: {}", e.getMessage());
                return new StructureData(List.of(), -1);
            }
        }

        private void collectStructureSightings(Level level, BlockPos playerPos, int chunkX, int chunkZ,
                List<NearbyStructureScan.Sighting> sightings) {
            try {
                // Already-loaded chunks only. getChunk(int, int) would generate or load.
                ChunkAccess chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null || !chunk.getStatus().isOrAfter(ChunkStatus.STRUCTURE_STARTS)) {
                    return;
                }

                for (Map.Entry<Structure, StructureStart> entry : chunk.getAllStarts().entrySet()) {
                    StructureStart structureStart = entry.getValue();
                    if (structureStart == null || !structureStart.isValid() || structureStart.getPieces().isEmpty()) {
                        continue;
                    }
                    String structureId = structureRegistryId(level, entry.getKey());
                    if (structureId == null) {
                        continue;
                    }
                    boolean inside = structureStart.getBoundingBox().isInside(playerPos);
                    BlockPos center = structureStart.getBoundingBox().getCenter();
                    double distance = Math.sqrt(playerPos.distSqr(center));
                    if (!NearbyStructureScan.countsAsNearby(inside, distance)) {
                        continue;
                    }
                    sightings.add(new NearbyStructureScan.Sighting(structureId, inside ? 0.0 : distance));
                }
            } catch (Exception e) {
                LOGGER.debug("Could not read structures in chunk ({}, {}): {}", chunkX, chunkZ, e.getMessage());
            }
        }

        /**
         * Registry id such as {@code minecraft:village_plains}. The structure type is not
         * an id: villages, ancient cities, and bastions all share {@code minecraft:jigsaw}.
         */
        private String structureRegistryId(Level level, Structure structure) {
            try {
                if (level == null || structure == null) {
                    return null;
                }
                return level.registryAccess()
                        .registry(Registries.STRUCTURE)
                        .map(registry -> registry.getKey(structure))
                        .map(ResourceLocation::toString)
                        .orElse(null);
            } catch (Exception e) {
                LOGGER.debug("Could not resolve structure id: {}", e.getMessage());
                return null;
            }
        }

        private int calculateStateHash() {
            return Objects.hash(
                    gameTime, yLevel, lightLevel, biomeId, dimensionId, isRaining,
                    health, isSneaking, isSprinting, isSwimming, isFlying, isRiding,
                    mainHandItem, nearbyHostileMobCount, mobsTargetingPlayer);
        }

        // Helper classes for data organization
        private static class MobData {
            final int hostileCount;
            final int passiveCount;
            final int targetingCount;
            final List<String> bossEntities;
            final double nearestHostileDistance;

            MobData(int hostileCount, int passiveCount, int targetingCount,
                    List<String> bossEntities, double nearestHostileDistance) {
                this.hostileCount = hostileCount;
                this.passiveCount = passiveCount;
                this.targetingCount = targetingCount;
                this.bossEntities = List.copyOf(bossEntities);
                this.nearestHostileDistance = nearestHostileDistance;
            }
        }

        private static class StructureData {
            final List<String> structures;
            final double nearestDistance;

            StructureData(List<String> structures, double nearestDistance) {
                this.structures = List.copyOf(structures);
                this.nearestDistance = nearestDistance;
            }
        }

        // IGameState implementation - all getters return raw values
        @Override
        public long getGameTime() {
            return gameTime;
        }

        @Override
        public long getTimestamp() {
            return timestamp;
        }

        @Override
        public int getYLevel() {
            return yLevel;
        }

        @Override
        public double getXPosition() {
            return xPosition;
        }

        @Override
        public double getZPosition() {
            return zPosition;
        }

        @Override
        public int getLightLevel() {
            return lightLevel;
        }

        @Override
        public int getSeaLevel() {
            return seaLevel;
        }

        @Override
        public boolean canSeeSky() {
            return canSeeSky;
        }

        @Override
        public String getBiomeId() {
            return biomeId;
        }

        @Override
        public Set<String> getBiomeTags() {
            return biomeTags;
        }

        @Override
        public float getBiomeTemperature() {
            return biomeTemperature;
        }

        @Override
        public String getDimensionId() {
            return dimensionId;
        }

        @Override
        public boolean hasCeiling() {
            return hasCeiling;
        }

        @Override
        public boolean isRaining() {
            return isRaining;
        }

        @Override
        public boolean isThundering() {
            return isThundering;
        }

        @Override
        public float getRainLevel() {
            return rainLevel;
        }

        @Override
        public float getHealth() {
            return health;
        }

        @Override
        public float getMaxHealth() {
            return maxHealth;
        }

        @Override
        public long getTimeSinceLastDamage() {
            return timeSinceLastDamage;
        }

        @Override
        public long getTimeSinceLastAttack() {
            return timeSinceLastAttack;
        }

        @Override
        public boolean isSneaking() {
            return isSneaking;
        }

        @Override
        public boolean isSprinting() {
            return isSprinting;
        }

        @Override
        public boolean isSwimming() {
            return isSwimming;
        }

        @Override
        public boolean isFlying() {
            return isFlying;
        }

        @Override
        public boolean isRiding() {
            return isRiding;
        }

        @Override
        public double getMovementSpeed() {
            return movementSpeed;
        }

        @Override
        public String getMainHandItem() {
            return mainHandItem;
        }

        @Override
        public String getOffHandItem() {
            return offHandItem;
        }

        @Override
        public List<String> getArmorItems() {
            return armorItems;
        }

        @Override
        public int getNearbyHostileMobCount() {
            return nearbyHostileMobCount;
        }

        @Override
        public int getNearbyPassiveMobCount() {
            return nearbyPassiveMobCount;
        }

        @Override
        public int getMobsTargetingPlayer() {
            return mobsTargetingPlayer;
        }

        @Override
        public List<String> getNearbyBossEntities() {
            return nearbyBossEntities;
        }

        @Override
        public double getDistanceToNearestHostile() {
            return distanceToNearestHostile;
        }

        @Override
        public List<String> getNearbyStructures() {
            return nearbyStructures;
        }

        @Override
        public double getDistanceToNearestStructure() {
            return distanceToNearestStructure;
        }

        @Override
        public int getStateHash() {
            return stateHash;
        }

        @Override
        public boolean isValid() {
            return gameTime >= 0 &&
                    timestamp > 0 &&
                    health >= 0 &&
                    maxHealth > 0 &&
                    biomeId != null &&
                    dimensionId != null;
        }

        @Override
        public String toString() {
            return "MinecraftGameState{" +
                    "gameTime=" + gameTime +
                    ", yLevel=" + yLevel +
                    ", biome='" + biomeId + '\'' +
                    ", dimension='" + dimensionId + '\'' +
                    ", health=" + health + "/" + maxHealth +
                    ", mobsTargeting=" + mobsTargetingPlayer +
                    ", raining=" + isRaining +
                    ", timestamp=" + timestamp +
                    '}';
        }
    }
}
