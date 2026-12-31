package com.kerkfleet.aimbientmusic.client.trigger;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.kerkfleet.aimbientmusic.client.gather.DangerSignals;
import com.kerkfleet.aimbientmusic.client.gather.EntityTickTimes;
import com.kerkfleet.aimbientmusic.client.gather.MoonPhaseSignals;
import com.kerkfleet.aimbientmusic.client.gather.SettlementProximity;
import com.kerkfleet.aimbientmusic.client.gather.SnapshotLabels;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.StructureSighting;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Builds an immutable {@link ContextSnapshot} from client-safe signals.
 *
 * This adapter does not read disk, make HTTP calls, or decode audio.
 * {@code ClientEvents} captures a snapshot here, then calls
 * {@code director.onTick(snapshot)}.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientContextAdapter {

    private final ClientContextSource source;
    private final Clock clock;
    private String sessionId;

    /**
     * Creates an adapter with an injected source and clock.
     *
     * @param source client-safe observation source
     * @param clock  clock used for damage timestamps
     */
    public ClientContextAdapter(ClientContextSource source, Clock clock) {
        this.source = Objects.requireNonNull(source, "source cannot be null");
        this.clock = Objects.requireNonNull(clock, "clock cannot be null");
        this.sessionId = newSessionId();
    }

    /**
     * Builds a snapshot when a player and level exist.
     *
     * @return snapshot, or empty when the adapter must not tick
     */
    public Optional<ContextSnapshot> capture() {
        if (!source.playerAndLevelPresent()) {
            return Optional.empty();
        }
        RawClientObservation observation = source.read();
        if (observation == null || !observation.playerAndLevelPresent()) {
            return Optional.empty();
        }
        return Optional.of(toSnapshot(observation));
    }

    /**
     * Starts a new session id. Dimension travel should keep the current session.
     */
    public void resetSession() {
        sessionId = newSessionId();
    }

    /**
     * Current session id.
     *
     * @return session id
     */
    public String sessionId() {
        return sessionId;
    }

    private ContextSnapshot toSnapshot(RawClientObservation observation) {
        long now = clock.millis();
        List<StructureSighting> structures = observation.structureDataAvailable()
                ? observation.structures()
                : List.of();
        double nearest = observation.nearestHostileDistance();
        if (observation.nearbyHostileCount() <= 0) {
            nearest = Double.POSITIVE_INFINITY;
        }
        String timeOfDay = SnapshotLabels.timeOfDay(observation.gameTime());
        DangerSignals.Result danger = DangerSignals.classify(
                observation.health(),
                observation.maxHealth(),
                observation.eyesInWater(),
                observation.airSupply(),
                observation.onFire(),
                observation.freezing());
        return new ContextSnapshot(
                sessionId,
                observation.dimension(),
                observation.biomeId(),
                observation.biomeTags(),
                observation.y(),
                observation.skyLight(),
                observation.canSeeSky(),
                observation.underground(),
                timeOfDay,
                SnapshotLabels.weather(
                        observation.thundering(),
                        observation.raining(),
                        observation.biomeTemperature(),
                        observation.biomePrecipitation()),
                observation.activity(),
                observation.elytraFlying(),
                observation.mounted(),
                observation.health(),
                observation.maxHealth(),
                EntityTickTimes.absoluteTimestamp(now, observation.timeSinceLastDamage()),
                EntityTickTimes.absoluteTimestamp(now, observation.timeSinceLastAttack()),
                observation.nearbyHostileCount(),
                nearest,
                observation.bossBarVisible(),
                observation.nearbyBossEntity(),
                copyStructures(structures),
                observation.structureDataAvailable(),
                observation.paused(),
                observation.environment(),
                observation.bossEntityId(),
                observation.biomeTemperature(),
                observation.biomePrecipitation(),
                observation.highAltitude(),
                observation.sheltered(),
                observation.deepUnderground(),
                SettlementProximity.nearSettlement(observation.nearbyVillagerCount()),
                observation.raidActive(),
                danger.inDanger(),
                danger.reason(),
                MoonPhaseSignals.forTimeOfDay(timeOfDay, observation.moonPhase()),
                observation.visibleHostileCountWithin12(),
                observation.countingAggroMobCount(),
                observation.combatThreatMobs(),
                observation.recentMobDamageHp(),
                EntityTickTimes.absoluteTimestamp(now, observation.timeSinceLastCombatDamage()));
    }

    private static List<StructureSighting> copyStructures(List<StructureSighting> structures) {
        return structures == null ? List.of() : new ArrayList<>(structures);
    }

    private static String newSessionId() {
        return UUID.randomUUID().toString();
    }
}
