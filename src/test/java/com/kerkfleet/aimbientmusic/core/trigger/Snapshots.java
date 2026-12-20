package com.kerkfleet.aimbientmusic.core.trigger;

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
        private long lastDamageTakenMillis = -1L;
        private long lastDamageDealtMillis = -1L;
        private int nearbyHostileCount = 0;
        private double nearestHostileDistance = Double.POSITIVE_INFINITY;
        private boolean bossBarVisible = false;
        private boolean nearbyBossEntity = false;
        private List<StructureSighting> structures = List.of();
        private boolean structureDataAvailable = true;
        private boolean paused = false;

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

        Builder elytraFlying(boolean elytraFlying) {
            this.elytraFlying = elytraFlying;
            return this;
        }

        Builder lastDamageTakenMillis(long lastDamageTakenMillis) {
            this.lastDamageTakenMillis = lastDamageTakenMillis;
            return this;
        }

        Builder hostileNearby() {
            this.nearbyHostileCount = 1;
            this.nearestHostileDistance = 8.0;
            return this;
        }

        Builder noHostile() {
            this.nearbyHostileCount = 0;
            this.nearestHostileDistance = Double.POSITIVE_INFINITY;
            return this;
        }

        Builder bossBarVisible(boolean bossBarVisible) {
            this.bossBarVisible = bossBarVisible;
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
                    lastDamageTakenMillis,
                    lastDamageDealtMillis,
                    nearbyHostileCount,
                    nearestHostileDistance,
                    bossBarVisible,
                    nearbyBossEntity,
                    structures,
                    structureDataAvailable,
                    paused);
        }
    }
}
