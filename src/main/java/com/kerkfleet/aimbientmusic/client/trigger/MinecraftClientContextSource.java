package com.kerkfleet.aimbientmusic.client.trigger;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.kerkfleet.aimbientmusic.client.MinecraftGameStateGatherer;
import com.kerkfleet.aimbientmusic.client.gather.ActivityDetector;
import com.kerkfleet.aimbientmusic.client.gather.BossPresence;
import com.kerkfleet.aimbientmusic.client.gather.LocationClassifier;
import com.kerkfleet.aimbientmusic.client.gather.NearbyStructureScan;
import com.kerkfleet.aimbientmusic.client.gather.SnapshotLabels;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.core.trigger.StructureSighting;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Reads client-safe signals from {@link MinecraftGameStateGatherer}.
 * Does no disk, HTTP, or audio decoding.
 */
@OnlyIn(Dist.CLIENT)
public final class MinecraftClientContextSource implements ClientContextSource {

    private final MinecraftGameStateGatherer gatherer;
    private final ActivityDetector activityDetector;

    /**
     * Creates a source backed by the Minecraft gatherer.
     *
     * @param gatherer      client gatherer
     * @param configManager configuration manager kept for existing wiring
     */
    public MinecraftClientContextSource(
            MinecraftGameStateGatherer gatherer, IConfigurationManager configManager) {
        this(gatherer, configManager, new ActivityDetector());
    }

    /**
     * Creates a source that reads sneak, building, and mining from a detector.
     *
     * @param gatherer          client gatherer
     * @param configManager     configuration manager kept for existing wiring
     * @param activityDetector  sneak, building, and mining detector
     */
    public MinecraftClientContextSource(
            MinecraftGameStateGatherer gatherer,
            IConfigurationManager configManager,
            ActivityDetector activityDetector) {
        this.gatherer = Objects.requireNonNull(gatherer, "gatherer cannot be null");
        Objects.requireNonNull(configManager, "configManager cannot be null");
        this.activityDetector = Objects.requireNonNull(
                activityDetector, "activityDetector cannot be null");
    }

    @Override
    public boolean playerAndLevelPresent() {
        return gatherer.isStateAvailable();
    }

    @Override
    public RawClientObservation read() {
        if (!gatherer.isStateAvailable()) {
            return RawClientObservation.unavailable();
        }
        IGameState state = gatherer.gatherState();
        boolean nearbyBoss = nearbyBossEntity(state.getNearbyBossEntities());
        double nearest = state.getDistanceToNearestHostile();
        if (nearest < 0.0) {
            nearest = Double.POSITIVE_INFINITY;
        }
        activityDetector.observeSneak(state.isSneaking());
        String vehicleLabel = "";
        if (state.isRiding() && !state.isSailing()) {
            vehicleLabel = SnapshotLabels.vehicleActivity(state.getVehicleTypeId());
        }
        String activity = SnapshotLabels.activity(
                state.isElytraFlying(),
                state.isFlying(),
                state.isSailing(),
                vehicleLabel,
                state.isSwimming(),
                state.isFishing(),
                state.isSleeping(),
                activityDetector.sneaking(),
                activityDetector.building(),
                activityDetector.mining(),
                state.isSprinting(),
                state.getMovementSpeed());
        if (state.isSpectator()) {
            activity = "spectator";
        }
        LocationClassifier.Location location = LocationClassifier.classify(
                state.isEyesInWater(),
                state.canSeeSky(),
                state.getYLevel(),
                state.getSeaLevel(),
                state.getMinBuildHeight(),
                state.getLightLevel(),
                state.getSkyLight(),
                state.getBiomeId(),
                state.getBiomeTags(),
                state.hasCeiling());
        return new RawClientObservation(
                true,
                state.getDimensionId(),
                state.getBiomeId(),
                state.getBiomeTags(),
                state.getYLevel(),
                state.getSkyLight(),
                state.canSeeSky(),
                location.underground(),
                state.getGameTime(),
                state.isRaining(),
                state.isThundering(),
                state.getBiomeTemperature(),
                activity,
                state.isElytraFlying(),
                state.isRiding(),
                state.getHealth(),
                state.getMaxHealth(),
                state.getTimeSinceLastDamage(),
                state.getTimeSinceLastAttack(),
                state.getNearbyHostileMobCount(),
                nearest,
                state.isBossBarVisible(),
                nearbyBoss,
                toSightings(gatherer.getLastStructureSightings()),
                state.isStructureDataAvailable(),
                state.isPaused(),
                location.environment(),
                BossPresence.nearestBossEntityId(state.getNearbyBossEntities()),
                state.getBiomePrecipitation(),
                location.highAltitude(),
                location.sheltered(),
                location.deepUnderground(),
                state.getNearbyVillagerCount(),
                state.isRaidActive(),
                state.isEyesInWater(),
                state.getAirSupply(),
                state.isOnFire(),
                state.isFreezing(),
                state.getMoonPhase(),
                state.getVisibleHostileCountWithin12(),
                state.getCountingAggroMobCount(),
                gatherer.getLastCombatThreatMobs(),
                gatherer.getLastRecentMobDamageHp(),
                state.getTimeSinceLastCombatDamage());
    }

    private static boolean nearbyBossEntity(List<String> bossEntities) {
        if (bossEntities == null || bossEntities.isEmpty()) {
            return false;
        }
        for (String entityTypeId : bossEntities) {
            if (BossPresence.isBossEntityType(entityTypeId)) {
                return true;
            }
        }
        return false;
    }

    private static List<StructureSighting> toSightings(List<NearbyStructureScan.Sighting> sightings) {
        if (sightings == null || sightings.isEmpty()) {
            return List.of();
        }
        List<StructureSighting> mapped = new ArrayList<>();
        for (NearbyStructureScan.Sighting sighting : sightings) {
            if (sighting == null || sighting.id() == null || sighting.id().isBlank()) {
                continue;
            }
            mapped.add(new StructureSighting(
                    sighting.id(),
                    sighting.originChunkX(),
                    sighting.originChunkZ(),
                    sighting.distance()));
        }
        return List.copyOf(mapped);
    }
}
