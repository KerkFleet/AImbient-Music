package com.kerkfleet.aimbientmusic.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.client.gather.AggroCounting;
import com.kerkfleet.aimbientmusic.client.gather.AggroCountingResult;
import com.kerkfleet.aimbientmusic.client.gather.AggroMobSample;
import com.kerkfleet.aimbientmusic.client.gather.BossBarVisibility;
import com.kerkfleet.aimbientmusic.client.gather.BossPresence;
import com.kerkfleet.aimbientmusic.client.gather.ClientAggroReader;
import com.kerkfleet.aimbientmusic.client.gather.ClientCombatMemory;
import com.kerkfleet.aimbientmusic.client.gather.ClientHostileLos;
import com.kerkfleet.aimbientmusic.client.gather.CombatQuietCancel;
import com.kerkfleet.aimbientmusic.client.gather.ClientNearbyMobScan;
import com.kerkfleet.aimbientmusic.client.gather.CountingAggroMob;
import com.kerkfleet.aimbientmusic.client.gather.DeathCombatReset;
import com.kerkfleet.aimbientmusic.client.gather.HostileProximity;
import com.kerkfleet.aimbientmusic.core.trigger.CombatThreatMob;
import com.kerkfleet.aimbientmusic.client.gather.SplitSlimeTracker;
import com.kerkfleet.aimbientmusic.client.gather.NearbyStructureScan;
import com.kerkfleet.aimbientmusic.client.gather.SettlementProximity;
import com.kerkfleet.aimbientmusic.client.gather.StructureSightingCollector;
import com.kerkfleet.aimbientmusic.configuration.DebugLogFlags;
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
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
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
    private Set<String> lastLoggedBiomeTags = Set.of();
    private final ClientCombatMemory combatMemory = new ClientCombatMemory();
    private final AggroCounting aggroCounting = new AggroCounting();
    private final SplitSlimeTracker splitSlimeTracker = new SplitSlimeTracker();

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
        logGatherIfEnabled(configManager);

        try {
            LocalPlayer player = minecraft.player;
            Level level = minecraft.level;

            if (player == null || level == null) {
                throw new GameStateGatheringException("Player or level is null, cannot gather state");
            }

            DeathCombatReset.resetIfDead(
                    player.getHealth(),
                    player.isAlive(),
                    combatMemory,
                    aggroCounting,
                    splitSlimeTracker);

            // Create implementation of IGameState with raw game data
            IGameState state = new MinecraftGameState(
                    minecraft,
                    player,
                    level,
                    System.currentTimeMillis(),
                    configManager,
                    combatMemory,
                    aggroCounting,
                    splitSlimeTracker);

            // Update cache
            lastState = state;
            lastStateTimestamp = System.currentTimeMillis();
            lastLoggedBiomeTags = logBiomeTagsIfNeeded(
                    configManager, state.getBiomeTags(), lastLoggedBiomeTags);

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
     * Clears latched client combat samples after logout, world leave, or death.
     */
    public void resetCombatMemory() {
        combatMemory.reset();
        aggroCounting.reset();
        splitSlimeTracker.reset();
        lastLoggedBiomeTags = Set.of();
    }

    /**
     * Per-second gather lines stay off unless context-gathering component logging is on.
     *
     * @param configManager YAML config, or null
     */
    public static void logGatherIfEnabled(IConfigurationManager configManager) {
        if (DebugLogFlags.componentEnabled(
                configManager, MusicConfigDefaults.Debug.LOG_CONTEXT_GATHERING)) {
            LOGGER.debug("Gathering Minecraft raw game state");
        }
    }

    /**
     * Biome-tag dumps stay off unless context-gathering logging is on. Otherwise
     * the gatherer logs only when the tag set changes.
     *
     * @param configManager YAML config, or null
     * @param tags          biome tags from this gather
     * @param previous      tags logged on the previous change, or empty
     * @return tags to remember for the next change-only comparison
     */
    public static Set<String> logBiomeTagsIfNeeded(
            IConfigurationManager configManager, Set<String> tags, Set<String> previous) {
        Set<String> current = tags == null ? Set.of() : Set.copyOf(tags);
        if (DebugLogFlags.componentEnabled(
                configManager, MusicConfigDefaults.Debug.LOG_CONTEXT_GATHERING)) {
            LOGGER.debug("Found {} biome tags for biome: {}", current.size(), current);
            return current;
        }
        Set<String> last = previous == null ? Set.of() : previous;
        if (!current.equals(last)) {
            LOGGER.debug("Biome tags changed: {}", current);
        }
        return current;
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
                "movementSpeed", "mainHandItem",
                "nearbyHostileMobCount",
                "nearbyBossEntities", "distanceToNearestHostile", "nearbyStructures",
                "distanceToNearestStructure", "nearbyVillagerCount", "raidActive",
                "airSupply", "onFire", "freezing", "moonPhase");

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
     * Counting threat mobs from the last successful gather.
     *
     * @return threat mobs
     */
    public List<CombatThreatMob> getLastCombatThreatMobs() {
        if (lastState instanceof MinecraftGameState state) {
            return state.combatThreatMobs;
        }
        return List.of();
    }

    /**
     * Mob damage taken within 5 s from the last successful gather.
     *
     * @return hit points
     */
    public float getLastRecentMobDamageHp() {
        if (lastState instanceof MinecraftGameState state) {
            return state.recentMobDamageHp;
        }
        return 0.0f;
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
        private final int airSupply;
        private final boolean onFire;
        private final boolean freezing;
        private final int moonPhase;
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
        private final long timeSinceLastCombatDamage;
        private final boolean isSneaking;
        private final boolean isSprinting;
        private final boolean isSwimming;
        private final boolean isFlying;
        private final boolean isElytraFlying;
        private final boolean isRiding;
        private final boolean isSailing;
        private final String vehicleTypeId;
        private final boolean isFishing;
        private final boolean isSleeping;
        private final boolean paused;
        private final double movementSpeed;
        private final String mainHandItem;
        private final int nearbyHostileMobCount;
        private final List<String> nearbyBossEntities;
        private final boolean bossBarVisible;
        private final int nearbyVillagerCount;
        private final boolean raidActive;
        private final double distanceToNearestHostile;
        private final int visibleHostileCountWithin12;
        private final int countingAggroMobCount;
        private final List<CombatThreatMob> combatThreatMobs;
        private final float recentMobDamageHp;
        private final boolean spectator;
        private final boolean creative;
        private final boolean peaceful;
        private final List<String> nearbyStructures;
        private final List<NearbyStructureScan.Sighting> structureSightings;
        private final boolean structureDataAvailable;
        private final double distanceToNearestStructure;

        public MinecraftGameState(Minecraft minecraft, LocalPlayer player, Level level, long timestamp,
                IConfigurationManager configManager, ClientCombatMemory combatMemory,
                AggroCounting aggroCounting, SplitSlimeTracker splitSlimeTracker) {
            this.timestamp = timestamp;
            ClientCombatMemory memory = combatMemory == null ? new ClientCombatMemory() : combatMemory;
            AggroCounting counting = aggroCounting == null ? new AggroCounting() : aggroCounting;
            SplitSlimeTracker splits = splitSlimeTracker == null
                    ? new SplitSlimeTracker()
                    : splitSlimeTracker;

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
            this.airSupply = player.getAirSupply();
            this.onFire = player.isOnFire();
            this.freezing = player.getTicksFrozen() > 0;
            this.moonPhase = level.getMoonPhase();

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
            boolean dead = DeathCombatReset.playerDead(this.health, player.isAlive());
            if (!dead) {
                observePlayerCombat(memory, player, timestamp);
            }
            this.isSneaking = player.isShiftKeyDown();
            this.isSprinting = player.isSprinting();
            this.isSwimming = player.isSwimming();
            this.isFlying = player.getAbilities().flying;
            this.isElytraFlying = player.isFallFlying();
            this.isRiding = player.isPassenger();
            Entity vehicle = player.getVehicle();
            this.isSailing = player.isPassenger() && vehicle instanceof Boat;
            this.vehicleTypeId = vehicle == null ? "" : entityTypeId(vehicle);
            this.isFishing = player.fishing != null;
            this.isSleeping = player.isSleeping();
            this.paused = minecraft.isPaused();
            this.movementSpeed = calculateMovementSpeed(player);

            // === EQUIPMENT DATA ===
            this.mainHandItem = getItemId(player.getMainHandItem());

            // === MOB DATA ===
            this.spectator = spectatorMode(minecraft, player);
            this.creative = player.isCreative();
            this.peaceful = level.getDifficulty() == Difficulty.PEACEFUL;
            if (!dead) {
                observeAttributedDamage(memory, player, timestamp);
            }
            var mobData = calculateMobData(
                    player, level, configManager, memory, counting, splits, timestamp,
                    dead || spectator || creative || peaceful);
            this.nearbyHostileMobCount = mobData.hostileCount;
            this.nearbyBossEntities = mobData.bossEntities;
            this.bossBarVisible = BossBarVisibility.isVisible(minecraft);
            this.nearbyVillagerCount = mobData.villagerCount;
            this.raidActive = BossBarVisibility.raidActive(minecraft);
            this.distanceToNearestHostile = mobData.nearestHostileDistance;
            this.visibleHostileCountWithin12 = mobData.visibleHostileCountWithin12;
            this.countingAggroMobCount = dead ? 0 : mobData.countingAggroMobCount;
            this.combatThreatMobs = dead ? List.of() : mobData.combatThreatMobs;
            this.recentMobDamageHp = dead ? 0.0f : memory.recentMobDamageHp(timestamp);
            this.timeSinceLastDamage = dead ? -1L : memory.millisSinceDamageTaken(timestamp);
            this.timeSinceLastAttack = dead ? -1L : memory.millisSinceDamageDealt(timestamp);
            this.timeSinceLastCombatDamage = dead ? -1L : memory.millisSinceCombatDamage(timestamp);

            // === STRUCTURE DATA ===
            var structureData = calculateStructureData(minecraft, player, level);
            this.nearbyStructures = structureData.structures;
            this.structureSightings = structureData.sightings;
            this.structureDataAvailable = structureData.structureDataAvailable;
            this.distanceToNearestStructure = structureData.nearestDistance;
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

                return tags;

            } catch (Exception e) {
                LOGGER.debug("Error getting biome tags: {}", e.getMessage());
                return Set.of();
            }
        }

        private static boolean spectatorMode(Minecraft minecraft, LocalPlayer player) {
            if (player.isSpectator()) {
                return true;
            }
            try {
                return minecraft.gameMode != null
                        && minecraft.gameMode.getPlayerMode() == GameType.SPECTATOR;
            } catch (RuntimeException e) {
                LOGGER.debug("Error reading spectator game mode: {}", e.getMessage());
                return false;
            }
        }

        private static void observeAttributedDamage(
                ClientCombatMemory memory, LocalPlayer player, long timestamp) {
            try {
                Entity attacker = ClientAggroReader.attackerEntity(player);
                if (attacker != null) {
                    memory.observeDamageTraded(timestamp, attacker.getId(), true);
                    if (attacker instanceof Mob mob) {
                        String entityTypeId = entityTypeId(mob);
                        boolean lineOfSight = ClientHostileLos.hasLineOfSight(player, mob);
                        AggroMobSample sample = ClientAggroReader.read(
                                player, mob, entityTypeId, lineOfSight);
                        if (CombatQuietCancel.hitPlayerCancels(sample)) {
                            memory.observeCombatDamage(timestamp);
                        }
                    }
                }
            } catch (RuntimeException e) {
                LOGGER.debug("Error attributing client damage source: {}", e.getMessage());
            }
        }

        private static void observePlayerCombat(
                ClientCombatMemory memory, LocalPlayer player, long timestamp) {
            try {
                // LocalPlayer.hurt is a no-op on the client, so tick timestamps stay unset.
                // Health drops and getLastDamageSource are the client-visible hit signals.
                boolean recentDamageSource = player.getLastDamageSource() != null;
                boolean mobDamage = ClientAggroReader.attackerEntity(player) instanceof Mob;
                memory.observePlayer(
                        timestamp,
                        player.getHealth(),
                        recentDamageSource,
                        player.getLastHurtByMobTimestamp(),
                        player.getLastHurtMobTimestamp(),
                        player.tickCount,
                        mobDamage);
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

        private MobData calculateMobData(
                LocalPlayer player,
                Level level,
                IConfigurationManager configManager,
                ClientCombatMemory memory,
                AggroCounting counting,
                SplitSlimeTracker splits,
                long timestamp,
                boolean timersSuppressed) {
            double bossDetectionRadius = readBossRadius(configManager);
            double searchRadius = ClientNearbyMobScan.searchRadius(bossDetectionRadius);

            List<BossSample> bossSamples = new ArrayList<>();
            List<HostileProximity.Sample> hostileSamples = new ArrayList<>();
            List<AggroMobSample> aggroSamples = new ArrayList<>();
            var seenHostileIds = ClientCombatMemory.newSeenIds();
            Set<Integer> seenEntityIds = new HashSet<>();
            int[] villagerCount = new int[] {0};

            scanEntities(
                    queryAabbEntities(player, level, searchRadius),
                    player,
                    searchRadius,
                    bossDetectionRadius,
                    memory,
                    timestamp,
                    bossSamples,
                    hostileSamples,
                    aggroSamples,
                    seenHostileIds,
                    seenEntityIds,
                    villagerCount,
                    false);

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
                        aggroSamples,
                        seenHostileIds,
                        seenEntityIds,
                        villagerCount,
                        true);
                proximity = HostileProximity.measure(hostileSamples);
            }
            addOutsideGhastHit(player, aggroSamples, seenEntityIds);
            memory.retainHostiles(seenHostileIds);
            var splitWaiting = splits.observe(aggroSamples, memory, timestamp);
            AggroCountingResult counted = counting.evaluate(
                    timestamp, aggroSamples, memory, timersSuppressed, splitWaiting);

            double nearestHostileDistance = ClientNearbyMobScan.reportedNearest(proximity);
            return new MobData(
                    proximity.count(),
                    nearestBossIds(bossSamples),
                    nearestHostileDistance,
                    villagerCount[0],
                    proximity.visibleCountWithin12(),
                    counted.mobCount(),
                    threatMobs(counted));
        }

        private static List<CombatThreatMob> threatMobs(AggroCountingResult counted) {
            List<CombatThreatMob> mobs = new ArrayList<>();
            for (CountingAggroMob mob : counted.countingMobs()) {
                if (mob == null) {
                    continue;
                }
                mobs.add(new CombatThreatMob(
                        mob.entityId(), mob.tough(), mob.countsTowardMobCount()));
            }
            return List.copyOf(mobs);
        }

        private static void addOutsideGhastHit(
                LocalPlayer player, List<AggroMobSample> aggroSamples, Set<Integer> seenEntityIds) {
            Entity attacker = ClientAggroReader.attackerEntity(player);
            if (!(attacker instanceof Ghast) || seenEntityIds.contains(attacker.getId())) {
                return;
            }
            aggroSamples.add(ClientAggroReader.outsideGhast(attacker.getId()));
            seenEntityIds.add(attacker.getId());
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
                List<AggroMobSample> aggroSamples,
                Set<Integer> seenHostileIds,
                Set<Integer> seenEntityIds,
                int[] villagerCount,
                boolean renderingFallback) {
            if (entities == null) {
                return;
            }
            for (Entity entity : entities) {
                try {
                    if (entity == null || seenEntityIds.contains(entity.getId())) {
                        continue;
                    }
                    double distance = entity.distanceTo(player);
                    if (renderingFallback
                            && !ClientNearbyMobScan.fallbackSamples(distance, searchRadius)) {
                        continue;
                    }
                    if (distance < 0.0 || distance > searchRadius) {
                        continue;
                    }
                    seenEntityIds.add(entity.getId());
                    String entityTypeId = entityTypeId(entity);
                    if (entity instanceof Villager
                            || SettlementProximity.isVillager(entityTypeId)) {
                        villagerCount[0]++;
                    }
                    if (BossPresence.nearbyBossEntity(entityTypeId, distance, bossDetectionRadius)) {
                        bossSamples.add(new BossSample(entityTypeId, distance));
                    }
                    if (entity instanceof Mob mob) {
                        // Zombie extends Monster and implements Enemy on the client.
                        boolean hostile = mob instanceof Enemy;
                        boolean countedMob = ClientAggroReader.scannedCombatMob(mob, entityTypeId);
                        boolean lineOfSight = countedMob
                                && ClientHostileLos.hasLineOfSight(player, mob);
                        hostileSamples.add(new HostileProximity.Sample(
                                hostile, distance, lineOfSight && hostile));
                        if (countedMob) {
                            memory.observeHostile(
                                    timestamp, mob.getId(), mob.getHealth(), seenHostileIds);
                            AggroMobSample sample = ClientAggroReader.read(
                                    player, mob, entityTypeId, lineOfSight);
                            aggroSamples.add(sample);
                            if (memory.millisSinceDamageTraded(mob.getId(), timestamp) == 0L
                                    && CombatQuietCancel.playerHitCancels(sample)) {
                                memory.observeCombatDamage(timestamp);
                            }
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

        // Helper classes for data organization
        private record BossSample(String entityTypeId, double distance) {
        }

        private static class MobData {
            final int hostileCount;
            final List<String> bossEntities;
            final double nearestHostileDistance;
            final int villagerCount;
            final int visibleHostileCountWithin12;
            final int countingAggroMobCount;
            final List<CombatThreatMob> combatThreatMobs;

            MobData(
                    int hostileCount,
                    List<String> bossEntities,
                    double nearestHostileDistance,
                    int villagerCount,
                    int visibleHostileCountWithin12,
                    int countingAggroMobCount,
                    List<CombatThreatMob> combatThreatMobs) {
                this.hostileCount = hostileCount;
                this.bossEntities = List.copyOf(bossEntities);
                this.nearestHostileDistance = nearestHostileDistance;
                this.villagerCount = villagerCount;
                this.visibleHostileCountWithin12 = visibleHostileCountWithin12;
                this.countingAggroMobCount = countingAggroMobCount;
                this.combatThreatMobs = combatThreatMobs == null
                        ? List.of()
                        : List.copyOf(combatThreatMobs);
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
        public int getAirSupply() {
            return airSupply;
        }

        @Override
        public boolean isOnFire() {
            return onFire;
        }

        @Override
        public boolean isFreezing() {
            return freezing;
        }

        @Override
        public int getMoonPhase() {
            return moonPhase;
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
        public long getTimeSinceLastCombatDamage() {
            return timeSinceLastCombatDamage;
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
        public boolean isRiding() {
            return isRiding;
        }

        @Override
        public boolean isSailing() {
            return isSailing;
        }

        @Override
        public String getVehicleTypeId() {
            return vehicleTypeId;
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
        public int getNearbyHostileMobCount() {
            return nearbyHostileMobCount;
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
        public int getNearbyVillagerCount() {
            return nearbyVillagerCount;
        }

        @Override
        public boolean isRaidActive() {
            return raidActive;
        }

        @Override
        public double getDistanceToNearestHostile() {
            return distanceToNearestHostile;
        }

        @Override
        public int getVisibleHostileCountWithin12() {
            return visibleHostileCountWithin12;
        }

        @Override
        public int getCountingAggroMobCount() {
            return countingAggroMobCount;
        }

        @Override
        public boolean isSpectator() {
            return spectator;
        }

        @Override
        public boolean isCreative() {
            return creative;
        }

        @Override
        public boolean isPeaceful() {
            return peaceful;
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
                    ", raining=" + isRaining +
                    ", timestamp=" + timestamp +
                    '}';
        }
    }
}
