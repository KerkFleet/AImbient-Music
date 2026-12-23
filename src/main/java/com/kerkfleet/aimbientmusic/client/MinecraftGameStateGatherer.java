package com.kerkfleet.aimbientmusic.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.client.gather.BossBarVisibility;
import com.kerkfleet.aimbientmusic.client.gather.BossPresence;
import com.kerkfleet.aimbientmusic.client.gather.ClientCombatMemory;
import com.kerkfleet.aimbientmusic.client.gather.ClientNearbyMobScan;
import com.kerkfleet.aimbientmusic.client.gather.HostileProximity;
import com.kerkfleet.aimbientmusic.client.gather.LiveCombatTargeting;
import com.kerkfleet.aimbientmusic.client.gather.NearbyStructureScan;
import com.kerkfleet.aimbientmusic.client.gather.StructureSightingCollector;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.foundation.gamestate.GameStateGathererMetadata;
import com.kerkfleet.aimbientmusic.foundation.gamestate.GameStateGatheringException;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameStateGatherer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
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

    // Minecraft instance for accessing game state
    private final Minecraft minecraft;

    // Configuration manager for accessing configurable radii
    private final IConfigurationManager configManager;

    // State caching
    private IGameState lastState;
    private long lastStateTimestamp;
    private final ClientCombatMemory combatMemory = new ClientCombatMemory();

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
            IGameState state = new MinecraftGameState(
                    minecraft, player, level, System.currentTimeMillis(), configManager, combatMemory);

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

    /**
     * Clears latched client combat samples after logout or world leave.
     */
    public void resetCombatMemory() {
        combatMemory.reset();
    }

    @Override
    public GameStateGathererMetadata getMetadata() {
        Set<String> supportedProperties = Set.of(
                "gameTime", "timestamp", "yLevel", "xPosition", "zPosition", "lightLevel",
                "seaLevel", "canSeeSky", "biomeId", "biomeTags", "biomeTemperature",
                "dimensionId", "hasCeiling", "isRaining", "isThundering", "rainLevel",
                "health", "maxHealth", "timeSinceLastDamage", "timeSinceLastAttack",
                "isSneaking", "isSprinting", "isSwimming", "isFlying", "isRiding",
                "isSailing", "isFishing", "isSleeping",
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
     * Nearby structure sightings from the last successful gather, including
     * origin chunks. Empty when the last state is missing or structure data
     * was unavailable.
     *
     * @return sightings with origin chunks
     */
    public List<NearbyStructureScan.Sighting> getLastStructureSightings() {
        if (lastState instanceof MinecraftGameState state) {
            return state.structureSightings;
        }
        return List.of();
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
        private final int skyLight;
        private final int seaLevel;
        private final int minBuildHeight;
        private final boolean canSeeSky;
        private final boolean eyesInWater;
        private final String biomeId;
        private final Set<String> biomeTags;
        private final float biomeTemperature;
        private final String biomePrecipitation;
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
        private final boolean isElytraFlying;
        private final boolean isRiding;
        private final boolean isSailing;
        private final boolean isFishing;
        private final boolean isSleeping;
        private final boolean paused;
        private final boolean windowFocused;
        private final double movementSpeed;
        private final String mainHandItem;
        private final String offHandItem;
        private final List<String> armorItems;
        private final int nearbyHostileMobCount;
        private final int nearbyPassiveMobCount;
        private final int mobsTargetingPlayer;
        private final List<String> nearbyBossEntities;
        private final boolean bossBarVisible;
        private final double distanceToNearestHostile;
        private final List<String> nearbyStructures;
        private final List<NearbyStructureScan.Sighting> structureSightings;
        private final boolean structureDataAvailable;
        private final double distanceToNearestStructure;
        private final int stateHash;

        public MinecraftGameState(Minecraft minecraft, LocalPlayer player, Level level, long timestamp,
                IConfigurationManager configManager, ClientCombatMemory combatMemory) {
            this.timestamp = timestamp;
            ClientCombatMemory memory = combatMemory == null ? new ClientCombatMemory() : combatMemory;

            BlockPos playerPos = player.blockPosition();

            // === TEMPORAL DATA ===
            this.gameTime = level.getDayTime();

            // === SPATIAL DATA ===
            this.yLevel = playerPos.getY();
            this.xPosition = player.getX();
            this.zPosition = player.getZ();
            this.lightLevel = level.getBrightness(LightLayer.BLOCK, playerPos);
            this.skyLight = level.getBrightness(LightLayer.SKY, playerPos);
            this.seaLevel = level.getSeaLevel();
            this.minBuildHeight = level.getMinBuildHeight();
            this.canSeeSky = level.canSeeSky(playerPos);
            this.eyesInWater = player.isEyeInFluid(FluidTags.WATER);

            // === BIOME DATA ===
            Biome biome = level.getBiome(playerPos).value();
            this.biomeId = getBiomeId(level, playerPos);
            this.biomeTags = getBiomeTags(level, playerPos);
            this.biomeTemperature = biome.getBaseTemperature();
            this.biomePrecipitation = precipitationLabel(biome, playerPos);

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
            observePlayerCombat(memory, player, timestamp);
            this.isSneaking = player.isCrouching();
            this.isSprinting = player.isSprinting();
            this.isSwimming = player.isSwimming();
            this.isFlying = player.getAbilities().flying;
            this.isElytraFlying = player.isFallFlying();
            this.isRiding = player.isPassenger();
            Entity vehicle = player.getVehicle();
            this.isSailing = player.isPassenger() && vehicle instanceof Boat;
            this.isFishing = player.fishing != null;
            this.isSleeping = player.isSleeping();
            this.paused = minecraft.isPaused();
            this.windowFocused = minecraft.isWindowActive();
            this.movementSpeed = calculateMovementSpeed(player);

            // === EQUIPMENT DATA ===
            this.mainHandItem = getItemId(player.getMainHandItem());
            this.offHandItem = getItemId(player.getOffhandItem());
            this.armorItems = getArmorItemIds(player);

            // === MOB DATA ===
            var mobData = calculateMobData(player, level, configManager, memory, timestamp);
            this.nearbyHostileMobCount = mobData.hostileCount;
            this.nearbyPassiveMobCount = mobData.passiveCount;
            this.mobsTargetingPlayer = mobData.targetingCount;
            this.nearbyBossEntities = mobData.bossEntities;
            this.bossBarVisible = BossBarVisibility.isVisible(minecraft);
            this.distanceToNearestHostile = mobData.nearestHostileDistance;
            this.timeSinceLastDamage = memory.millisSinceDamageTaken(timestamp);
            this.timeSinceLastAttack = memory.millisSinceDamageDealt(timestamp);

            // === STRUCTURE DATA ===
            var structureData = calculateStructureData(minecraft, player, level);
            this.nearbyStructures = structureData.structures;
            this.structureSightings = structureData.sightings;
            this.structureDataAvailable = structureData.structureDataAvailable;
            this.distanceToNearestStructure = structureData.nearestDistance;

            // Calculate state hash for efficient comparison
            this.stateHash = calculateStateHash();
        }

        private static String precipitationLabel(Biome biome, BlockPos playerPos) {
            try {
                Biome.Precipitation precipitation = biome.getPrecipitationAt(playerPos);
                if (precipitation == Biome.Precipitation.SNOW) {
                    return "snow";
                }
                if (precipitation == Biome.Precipitation.RAIN) {
                    return "rain";
                }
                if (precipitation == Biome.Precipitation.NONE) {
                    return "none";
                }
                return "";
            } catch (RuntimeException failure) {
                LOGGER.debug("Error getting biome precipitation: {}", failure.getMessage());
                return "";
            }
        }

        private static List<String> nearestBossIds(List<BossSample> samples) {
            if (samples == null || samples.isEmpty()) {
                return List.of();
            }
            List<BossSample> ordered = new ArrayList<>(samples);
            ordered.sort(Comparator.comparingDouble(BossSample::distance)
                    .thenComparing(BossSample::entityTypeId));
            List<String> ids = new ArrayList<>(ordered.size());
            for (BossSample sample : ordered) {
                ids.add(sample.entityTypeId());
            }
            return List.copyOf(ids);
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

        private static void observePlayerCombat(
                ClientCombatMemory memory, LocalPlayer player, long timestamp) {
            try {
                // LocalPlayer.hurt is a no-op on the client, so tick timestamps stay unset.
                // Health drops and getLastDamageSource are the client-visible hit signals.
                boolean recentDamageSource = player.getLastDamageSource() != null;
                memory.observePlayer(
                        timestamp,
                        player.getHealth(),
                        recentDamageSource,
                        player.getLastHurtByMobTimestamp(),
                        player.getLastHurtMobTimestamp(),
                        player.tickCount);
            } catch (RuntimeException e) {
                LOGGER.debug("Error observing client combat damage: {}", e.getMessage());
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

        private MobData calculateMobData(
                LocalPlayer player,
                Level level,
                IConfigurationManager configManager,
                ClientCombatMemory memory,
                long timestamp) {
            double bossDetectionRadius = readBossRadius(configManager);
            double searchRadius = ClientNearbyMobScan.searchRadius(bossDetectionRadius);

            List<BossSample> bossSamples = new ArrayList<>();
            List<HostileProximity.Sample> hostileSamples = new ArrayList<>();
            var seenHostileIds = ClientCombatMemory.newSeenIds();
            int[] passiveCount = {0};
            Set<Integer> seenEntityIds = new HashSet<>();

            scanEntities(
                    queryAabbEntities(player, level, searchRadius),
                    player,
                    searchRadius,
                    bossDetectionRadius,
                    memory,
                    timestamp,
                    bossSamples,
                    hostileSamples,
                    seenHostileIds,
                    seenEntityIds,
                    passiveCount);

            HostileProximity.Result proximity = HostileProximity.measure(hostileSamples);
            if (ClientNearbyMobScan.needsRenderingFallback(proximity)) {
                scanEntities(
                        renderingEntities(level),
                        player,
                        searchRadius,
                        bossDetectionRadius,
                        memory,
                        timestamp,
                        bossSamples,
                        hostileSamples,
                        seenHostileIds,
                        seenEntityIds,
                        passiveCount);
                proximity = HostileProximity.measure(hostileSamples);
            }
            memory.retainHostiles(seenHostileIds);

            double nearestHostileDistance = ClientNearbyMobScan.reportedNearest(proximity);
            // Live combat still reads targeting count until this path is replaced.
            // Client targeting AI is not reliable, so nearby hostiles feed that field.
            int targetingCount = LiveCombatTargeting.targetingCount(proximity.count());
            return new MobData(proximity.count(), passiveCount[0], targetingCount,
                    nearestBossIds(bossSamples), nearestHostileDistance);
        }

        private static double readBossRadius(IConfigurationManager configManager) {
            try {
                return ClientNearbyMobScan.bossRadius(configManager.getConfig(
                        MusicConfigDefaults.CombatDetection.BOSS_PROXIMITY_RADIUS_BLOCKS));
            } catch (RuntimeException e) {
                LOGGER.debug("Error reading boss proximity radius: {}", e.getMessage());
                return ClientNearbyMobScan.DEFAULT_BOSS_RADIUS_BLOCKS;
            }
        }

        private static List<Entity> queryAabbEntities(
                LocalPlayer player, Level level, double searchRadius) {
            try {
                return level.getEntitiesOfClass(
                        Entity.class,
                        player.getBoundingBox().inflate(searchRadius));
            } catch (RuntimeException e) {
                LOGGER.debug("Error querying nearby entities: {}", e.getMessage());
                return List.of();
            }
        }

        private static Iterable<Entity> renderingEntities(Level level) {
            if (!(level instanceof ClientLevel clientLevel)) {
                return List.of();
            }
            try {
                return clientLevel.entitiesForRendering();
            } catch (RuntimeException e) {
                LOGGER.debug("Error reading client rendering entities: {}", e.getMessage());
                return List.of();
            }
        }

        private static void scanEntities(
                Iterable<Entity> entities,
                LocalPlayer player,
                double searchRadius,
                double bossDetectionRadius,
                ClientCombatMemory memory,
                long timestamp,
                List<BossSample> bossSamples,
                List<HostileProximity.Sample> hostileSamples,
                Set<Integer> seenHostileIds,
                Set<Integer> seenEntityIds,
                int[] passiveCount) {
            if (entities == null) {
                return;
            }
            for (Entity entity : entities) {
                try {
                    if (entity == null || !seenEntityIds.add(entity.getId())) {
                        continue;
                    }
                    double distance = entity.distanceTo(player);
                    if (distance < 0.0 || distance > searchRadius) {
                        continue;
                    }
                    String entityTypeId = entityTypeId(entity);
                    if (BossPresence.nearbyBossEntity(entityTypeId, distance, bossDetectionRadius)) {
                        bossSamples.add(new BossSample(entityTypeId, distance));
                    }
                    if (entity instanceof Mob mob) {
                        // Zombie extends Monster and implements Enemy on the client.
                        boolean hostile = mob instanceof Enemy;
                        hostileSamples.add(new HostileProximity.Sample(hostile, distance));
                        if (hostile) {
                            memory.observeHostile(
                                    timestamp, mob.getId(), mob.getHealth(), seenHostileIds);
                        } else {
                            passiveCount[0]++;
                        }
                    }
                } catch (RuntimeException e) {
                    LOGGER.debug("Error sampling nearby entity: {}", e.getMessage());
                }
            }
        }

        private static String entityTypeId(Entity entity) {
            try {
                ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
                return key != null ? key.toString() : entity.getType().toString();
            } catch (RuntimeException e) {
                return entity.getType().toString();
            }
        }

        private StructureData calculateStructureData(Minecraft minecraft, LocalPlayer player, Level level) {
            try {
                StructureSightingCollector.ScanResult scan = StructureSightingCollector.scan(
                        minecraft, level, player.blockPosition());
                List<NearbyStructureScan.Sighting> sightings = scan.sightings();
                List<String> nearbyStructures = NearbyStructureScan.nearestFirst(sightings);
                double nearestDistance = -1;
                for (NearbyStructureScan.Sighting sighting : sightings) {
                    if (nearestDistance < 0 || sighting.distance() < nearestDistance) {
                        nearestDistance = sighting.distance();
                    }
                }
                return new StructureData(
                        nearbyStructures, sightings, scan.structureDataAvailable(), nearestDistance);

            } catch (Exception e) {
                LOGGER.debug("Error calculating structure data: {}", e.getMessage());
                return new StructureData(List.of(), List.of(), false, -1);
            }
        }

        private int calculateStateHash() {
            return Objects.hash(
                    gameTime, yLevel, lightLevel, biomeId, dimensionId, isRaining,
                    health, isSneaking, isSprinting, isSwimming, isFlying, isRiding,
                    isSailing, isFishing, isSleeping,
                    mainHandItem, nearbyHostileMobCount, mobsTargetingPlayer);
        }

        // Helper classes for data organization
        private record BossSample(String entityTypeId, double distance) {
        }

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
            final List<NearbyStructureScan.Sighting> sightings;
            final boolean structureDataAvailable;
            final double nearestDistance;

            StructureData(
                    List<String> structures,
                    List<NearbyStructureScan.Sighting> sightings,
                    boolean structureDataAvailable,
                    double nearestDistance) {
                this.structures = List.copyOf(structures);
                this.sightings = List.copyOf(sightings);
                this.structureDataAvailable = structureDataAvailable;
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
        public int getSkyLight() {
            return skyLight;
        }

        @Override
        public int getSeaLevel() {
            return seaLevel;
        }

        @Override
        public int getMinBuildHeight() {
            return minBuildHeight;
        }

        @Override
        public boolean canSeeSky() {
            return canSeeSky;
        }

        @Override
        public boolean isEyesInWater() {
            return eyesInWater;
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
        public String getBiomePrecipitation() {
            return biomePrecipitation;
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
        public boolean isElytraFlying() {
            return isElytraFlying;
        }

        @Override
        public boolean isPaused() {
            return paused;
        }

        @Override
        public boolean isWindowFocused() {
            return windowFocused;
        }

        @Override
        public boolean isRiding() {
            return isRiding;
        }

        @Override
        public boolean isSailing() {
            return isSailing;
        }

        @Override
        public boolean isFishing() {
            return isFishing;
        }

        @Override
        public boolean isSleeping() {
            return isSleeping;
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
        public boolean isBossBarVisible() {
            return bossBarVisible;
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
        public boolean isStructureDataAvailable() {
            return structureDataAvailable;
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
