package com.kerkfleet.aimbientmusic.client.trigger;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.kerkfleet.aimbientmusic.client.MinecraftGameStateGatherer;
import com.kerkfleet.aimbientmusic.client.gather.BossPresence;
import com.kerkfleet.aimbientmusic.client.gather.NearbyStructureScan;
import com.kerkfleet.aimbientmusic.client.gather.SnapshotLabels;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.core.trigger.StructureSighting;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.strategy.context.ActivityDetectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.UndergroundDetectionStrategy;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Reads client-safe signals from {@link MinecraftGameStateGatherer}.
 * Does no disk, HTTP, or audio decoding.
 */
@OnlyIn(Dist.CLIENT)
public final class MinecraftClientContextSource implements ClientContextSource {

    private final MinecraftGameStateGatherer gatherer;
    private final UndergroundDetectionStrategy undergroundDetection;
    private final ActivityDetectionStrategy activityDetection;

    /**
     * Creates a source backed by the Minecraft gatherer.
     *
     * @param gatherer      client gatherer
     * @param configManager configuration for underground detection
     */
    public MinecraftClientContextSource(
            MinecraftGameStateGatherer gatherer, IConfigurationManager configManager) {
        this.gatherer = Objects.requireNonNull(gatherer, "gatherer cannot be null");
        this.undergroundDetection = new UndergroundDetectionStrategy(
                Objects.requireNonNull(configManager, "configManager cannot be null"));
        this.activityDetection = new ActivityDetectionStrategy();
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
        String activity = activityDetection.detectActivity(state).getActivity();
        if (activity == null || activity.isBlank()) {
            activity = SnapshotLabels.activity(
                    state.isElytraFlying(),
                    state.isFlying(),
                    state.isRiding(),
                    state.isSwimming(),
                    state.isSprinting(),
                    state.getMovementSpeed());
        }
        return new RawClientObservation(
                true,
                state.getDimensionId(),
                state.getBiomeId(),
                state.getBiomeTags(),
                state.getYLevel(),
                state.getSkyLight(),
                state.canSeeSky(),
                undergroundDetection.isUnderground(state),
                state.getGameTime(),
                state.isRaining(),
                state.isThundering(),
                state.getBiomeTemperature(),
                activity,
                state.isElytraFlying(),
                state.isRiding(),
                state.getHealth(),
                state.getTimeSinceLastDamage(),
                state.getTimeSinceLastAttack(),
                state.getNearbyHostileMobCount(),
                nearest,
                state.isBossBarVisible(),
                nearbyBoss,
                toSightings(gatherer.getLastStructureSightings()),
                state.isStructureDataAvailable(),
                state.isPaused(),
                state.isWindowFocused());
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
                    sighting.id(), sighting.originChunkX(), sighting.originChunkZ()));
        }
        return List.copyOf(mapped);
    }
}
