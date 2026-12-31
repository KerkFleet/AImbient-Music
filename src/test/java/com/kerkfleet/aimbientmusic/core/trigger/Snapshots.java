package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Snapshot fixtures for stabilizer tests.
 */
final class Snapshots {

    static final String SESSION = "session-1";

    private Snapshots() {
    }

    static ContextSnapshot plains() {
        return builder().build();
    }

    static Builder builder() {
        return new Builder();
    }

    static final class Builder {
        private String sessionId = SESSION;
        private String dimension = "overworld";
        private String biomeId = "minecraft:plains";
        private Set<String> biomeTags = Set.of("minecraft:is_overworld");
        private int y = 64;
        private int skyLight = 15;
        private boolean canSeeSky = true;
        private boolean underground = false;
        private String timeOfDay = "day";
        private String weather = "clear";
        private String activity = "exploring";
        private boolean elytraFlying = false;
        private boolean mounted = false;
        private float health = 20.0f;
        private float maxHealth = 20.0f;
        private long lastDamageTakenMillis = -1L;
        private long lastDamageDealtMillis = -1L;
        private int nearbyHostileCount = 0;
        private double nearestHostileDistance = Double.POSITIVE_INFINITY;
        private int visibleHostileCountWithin12 = 0;
        private int countingAggroMobCount = 0;
        private List<CombatThreatMob> combatThreatMobs = List.of();
        private float recentMobDamageHp = 0.0f;
        private long lastCombatDamageMillis = -1L;
        private boolean bossBarVisible = false;
        private boolean nearbyBossEntity = false;
        private List<StructureSighting> structures = List.of();
        private boolean structureDataAvailable = true;
        private boolean paused = false;
        private String environment;
        private String bossEntityId = "";
        private float biomeTemperature = 0.8f;
        private String biomePrecipitation = "";
        private boolean highAltitude = false;
        private boolean sheltered = false;
        private boolean deepUnderground = false;

        Builder sessionId(String sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        Builder dimension(String dimension) {
            this.dimension = dimension;
            return this;
        }

        Builder biomeId(String biomeId) {
            this.biomeId = biomeId;
            return this;
        }

        Builder underground(boolean underground) {
            this.underground = underground;
            this.canSeeSky = !underground;
            this.skyLight = underground ? 0 : 15;
            this.y = underground ? 20 : 64;
            return this;
        }

        Builder activity(String activity) {
            this.activity = activity;
            return this;
        }

        Builder timeOfDay(String timeOfDay) {
            this.timeOfDay = timeOfDay;
            return this;
        }

        Builder weather(String weather) {
            this.weather = weather;
            return this;
        }

        Builder health(float health) {
            this.health = health;
            return this;
        }

        Builder maxHealth(float maxHealth) {
            this.maxHealth = maxHealth;
            return this;
        }

        Builder elytraFlying(boolean elytraFlying) {
            this.elytraFlying = elytraFlying;
            return this;
        }

        Builder lastDamageTakenMillis(long lastDamageTakenMillis) {
            this.lastDamageTakenMillis = lastDamageTakenMillis;
            return this;
        }

        Builder lastDamageDealtMillis(long lastDamageDealtMillis) {
            this.lastDamageDealtMillis = lastDamageDealtMillis;
            return this;
        }

        Builder hostileNearby() {
            this.nearbyHostileCount = 1;
            this.nearestHostileDistance = 8.0;
            this.countingAggroMobCount = 1;
            return this;
        }

        Builder combatMusicNearby() {
            return combatMusic();
        }

        Builder nearbyHostiles(int count, double nearestDistance) {
            this.nearbyHostileCount = count;
            this.nearestHostileDistance = nearestDistance;
            this.countingAggroMobCount = count;
            return this;
        }

        Builder nearbyHostilesWithoutAggro(int count, double nearestDistance) {
            this.nearbyHostileCount = count;
            this.nearestHostileDistance = nearestDistance;
            this.countingAggroMobCount = 0;
            return this;
        }

        Builder visibleHostilesWithin12(int count) {
            this.visibleHostileCountWithin12 = count;
            return this;
        }

        Builder countingAggroMobs(int count) {
            this.countingAggroMobCount = count;
            return this;
        }

        Builder combatThreatMobs(CombatThreatMob... mobs) {
            this.combatThreatMobs = mobs == null ? List.of() : List.of(mobs);
            this.countingAggroMobCount = this.combatThreatMobs.size();
            return this;
        }

        Builder basicCountingMobs(int count) {
            List<CombatThreatMob> mobs = new ArrayList<>();
            for (int i = 1; i <= count; i++) {
                mobs.add(CombatThreatMob.basic(i));
            }
            this.combatThreatMobs = List.copyOf(mobs);
            this.countingAggroMobCount = count;
            this.nearbyHostileCount = Math.max(this.nearbyHostileCount, count);
            if (count > 0 && Double.isInfinite(this.nearestHostileDistance)) {
                this.nearestHostileDistance = 8.0;
            }
            return this;
        }

        Builder toughCountingMob(int entityId) {
            this.combatThreatMobs = List.of(CombatThreatMob.tough(entityId));
            this.countingAggroMobCount = 1;
            this.nearbyHostileCount = Math.max(this.nearbyHostileCount, 1);
            if (Double.isInfinite(this.nearestHostileDistance)) {
                this.nearestHostileDistance = 8.0;
            }
            return this;
        }

        Builder recentMobDamageHp(float recentMobDamageHp) {
            this.recentMobDamageHp = recentMobDamageHp;
            return this;
        }

        Builder combatMusic() {
            return basicCountingMobs(3);
        }

        Builder combatDamage(long lastCombatDamageMillis) {
            this.lastCombatDamageMillis = lastCombatDamageMillis;
            return this;
        }

        Builder noHostile() {
            this.nearbyHostileCount = 0;
            this.nearestHostileDistance = Double.POSITIVE_INFINITY;
            this.visibleHostileCountWithin12 = 0;
            this.countingAggroMobCount = 0;
            return this;
        }

        Builder bossBarVisible(boolean bossBarVisible) {
            this.bossBarVisible = bossBarVisible;
            return this;
        }

        Builder nearbyBossEntity(boolean nearbyBossEntity) {
            this.nearbyBossEntity = nearbyBossEntity;
            return this;
        }

        Builder bossEntityId(String bossEntityId) {
            this.bossEntityId = bossEntityId;
            return this;
        }

        Builder environment(String environment) {
            this.environment = environment;
            return this;
        }

        Builder biomeTemperature(float biomeTemperature) {
            this.biomeTemperature = biomeTemperature;
            return this;
        }

        Builder biomePrecipitation(String biomePrecipitation) {
            this.biomePrecipitation = biomePrecipitation;
            return this;
        }

        Builder highAltitude(boolean highAltitude) {
            this.highAltitude = highAltitude;
            return this;
        }

        Builder sheltered(boolean sheltered) {
            this.sheltered = sheltered;
            return this;
        }

        Builder deepUnderground(boolean deepUnderground) {
            this.deepUnderground = deepUnderground;
            return this;
        }

        Builder y(int y) {
            this.y = y;
            return this;
        }

        Builder structures(StructureSighting... sightings) {
            this.structures = List.of(sightings);
            return this;
        }

        Builder structureDataAvailable(boolean structureDataAvailable) {
            this.structureDataAvailable = structureDataAvailable;
            return this;
        }

        Builder paused(boolean paused) {
            this.paused = paused;
            return this;
        }

        ContextSnapshot build() {
            String resolvedEnvironment = environment;
            if (resolvedEnvironment == null) {
                resolvedEnvironment = underground
                        ? "CAVE"
                        : ("swimming".equals(activity) ? "UNDERWATER" : "SURFACE");
            }
            return new ContextSnapshot(
                    sessionId,
                    dimension,
                    biomeId,
                    biomeTags,
                    y,
                    skyLight,
                    canSeeSky,
                    underground,
                    timeOfDay,
                    weather,
                    activity,
                    elytraFlying,
                    mounted,
                    health,
                    maxHealth,
                    lastDamageTakenMillis,
                    lastDamageDealtMillis,
                    nearbyHostileCount,
                    nearestHostileDistance,
                    bossBarVisible,
                    nearbyBossEntity,
                    structures,
                    structureDataAvailable,
                    paused,
                    resolvedEnvironment,
                    bossEntityId,
                    biomeTemperature,
                    biomePrecipitation,
                    highAltitude,
                    sheltered,
                    deepUnderground,
                    false,
                    false,
                    false,
                    "",
                    null,
                    visibleHostileCountWithin12,
                    countingAggroMobCount,
                    combatThreatMobs,
                    recentMobDamageHp,
                    lastCombatDamageMillis);
        }
    }
}
