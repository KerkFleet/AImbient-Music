package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Immutable client-safe observation consumed by {@link ContextStabilizer}.
 *
 * Damage timestamps use the same millisecond clock injected into the
 * stabilizer. A negative timestamp means no damage has been recorded.
 * {@code nearestHostileDistance} is {@link Double#POSITIVE_INFINITY} when no
 * hostile is nearby. {@code visibleHostileCountWithin12} is the client-only
 * count of Enemy mobs within 12 blocks that have line of sight.
 * {@code countingAggroMobCount} is the count of mobs that currently count as
 * engaged aggro. Distance alone does not populate this value.
 * {@code combatThreatMobs} lists those counting mobs for the threat table.
 * {@code recentMobDamageHp} is mob damage taken within 5 s.
 * {@code lastCombatDamageMillis} is the last cancel-eligible combat damage
 * trade. Fall, lava, fire, drowning, and hits on passives or unprovoked
 * neutrals do not populate this value.
 * {@code structureDataAvailable} is false when the client
 * level exposes no structure starts.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record ContextSnapshot(
        String sessionId,
        String dimension,
        String biomeId,
        Set<String> biomeTags,
        int y,
        int skyLight,
        boolean canSeeSky,
        boolean underground,
        String timeOfDay,
        String weather,
        String activity,
        boolean elytraFlying,
        boolean mounted,
        float health,
        float maxHealth,
        long lastDamageTakenMillis,
        long lastDamageDealtMillis,
        int nearbyHostileCount,
        double nearestHostileDistance,
        boolean bossBarVisible,
        boolean nearbyBossEntity,
        List<StructureSighting> structures,
        boolean structureDataAvailable,
        boolean paused,
        String environment,
        String bossEntityId,
        float biomeTemperature,
        String biomePrecipitation,
        boolean highAltitude,
        boolean sheltered,
        boolean deepUnderground,
        boolean nearSettlement,
        boolean raidActive,
        boolean inDanger,
        String dangerReason,
        Integer moonPhase,
        int visibleHostileCountWithin12,
        int countingAggroMobCount,
        List<CombatThreatMob> combatThreatMobs,
        float recentMobDamageHp,
        long lastCombatDamageMillis) {

    /**
     * Copies collections and rejects missing identity fields.
     */
    public ContextSnapshot {
        sessionId = requireText(sessionId, "sessionId");
        dimension = requireText(dimension, "dimension");
        biomeId = requireText(biomeId, "biomeId");
        timeOfDay = requireText(timeOfDay, "timeOfDay");
        weather = requireText(weather, "weather");
        activity = requireText(activity, "activity");
        biomeTags = biomeTags == null ? Set.of() : Set.copyOf(biomeTags);
        structures = structures == null ? List.of() : List.copyOf(structures);
        if (maxHealth <= 0.0f) {
            maxHealth = 20.0f;
        }
        if (nearbyHostileCount < 0) {
            nearbyHostileCount = 0;
        }
        if (visibleHostileCountWithin12 < 0) {
            visibleHostileCountWithin12 = 0;
        }
        if (countingAggroMobCount < 0) {
            countingAggroMobCount = 0;
        }
        combatThreatMobs = combatThreatMobs == null ? List.of() : List.copyOf(combatThreatMobs);
        if (recentMobDamageHp < 0.0f || Float.isNaN(recentMobDamageHp)) {
            recentMobDamageHp = 0.0f;
        }
        if (lastCombatDamageMillis < 0L) {
            lastCombatDamageMillis = -1L;
        }
        if (Double.isNaN(nearestHostileDistance) || nearestHostileDistance < 0.0) {
            nearestHostileDistance = Double.POSITIVE_INFINITY;
        }
        environment = ContextFingerprint.normalizeEnvironment(environment, underground, activity);
        underground = ContextFingerprint.ENVIRONMENT_CAVE.equals(environment);
        bossEntityId = bossEntityId == null ? "" : bossEntityId;
        biomePrecipitation = ContextFingerprint.normalizePrecipitation(biomePrecipitation);
        if (ContextFingerprint.ENVIRONMENT_CAVE.equals(environment)) {
            sheltered = false;
        }
        dangerReason = ContextFingerprint.normalizeDangerReason(dangerReason);
        moonPhase = ContextFingerprint.normalizeMoonPhase(moonPhase);
        if (!inDanger) {
            dangerReason = "";
        }
    }

    /**
     * Builds a snapshot with Phase 1c location fields at their defaults.
     */
    public ContextSnapshot(
            String sessionId,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            String timeOfDay,
            String weather,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            long lastDamageTakenMillis,
            long lastDamageDealtMillis,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused) {
        this(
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
                20.0f,
                lastDamageTakenMillis,
                lastDamageDealtMillis,
                nearbyHostileCount,
                nearestHostileDistance,
                bossBarVisible,
                nearbyBossEntity,
                structures,
                structureDataAvailable,
                paused,
                ContextFingerprint.defaultEnvironment(underground, activity),
                "",
                0.0f,
                "",
                false,
                false,
                false);
    }

    /**
     * Builds a snapshot with settlement, raid, danger, and moon fields absent.
     */
    public ContextSnapshot(
            String sessionId,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            String timeOfDay,
            String weather,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            float maxHealth,
            long lastDamageTakenMillis,
            long lastDamageDealtMillis,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused,
            String environment,
            String bossEntityId,
            float biomeTemperature,
            String biomePrecipitation,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground) {
        this(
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
                environment,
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
                0,
                0,
                List.of(),
                0.0f,
                -1L);
    }

    /**
     * Builds a snapshot with settlement, raid, danger, and moon fields absent
     * and an explicit visible-hostile count.
     */
    public ContextSnapshot(
            String sessionId,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            String timeOfDay,
            String weather,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            float maxHealth,
            long lastDamageTakenMillis,
            long lastDamageDealtMillis,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused,
            String environment,
            String bossEntityId,
            float biomeTemperature,
            String biomePrecipitation,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground,
            int visibleHostileCountWithin12) {
        this(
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
                environment,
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
                0,
                List.of(),
                0.0f,
                -1L);
    }

    /**
     * Builds a snapshot with settlement defaults, a visible-hostile count,
     * and a counting-aggro count.
     */
    public ContextSnapshot(
            String sessionId,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            String timeOfDay,
            String weather,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            float maxHealth,
            long lastDamageTakenMillis,
            long lastDamageDealtMillis,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused,
            String environment,
            String bossEntityId,
            float biomeTemperature,
            String biomePrecipitation,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground,
            int visibleHostileCountWithin12,
            int countingAggroMobCount) {
        this(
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
                environment,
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
                List.of(),
                0.0f,
                -1L);
    }

    /**
     * Builds a snapshot with settlement defaults, a visible-hostile count,
     * a counting-aggro count, threat rows, recent mob damage, and a
     * combat-damage timestamp.
     */
    public ContextSnapshot(
            String sessionId,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            String timeOfDay,
            String weather,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            float maxHealth,
            long lastDamageTakenMillis,
            long lastDamageDealtMillis,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused,
            String environment,
            String bossEntityId,
            float biomeTemperature,
            String biomePrecipitation,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground,
            int visibleHostileCountWithin12,
            int countingAggroMobCount,
            List<CombatThreatMob> combatThreatMobs,
            float recentMobDamageHp,
            long lastCombatDamageMillis) {
        this(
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
                environment,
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

    /**
     * Builds a snapshot with threat rows and recent mob damage. Combat-damage
     * time defaults to none.
     */
    public ContextSnapshot(
            String sessionId,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            String timeOfDay,
            String weather,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            float maxHealth,
            long lastDamageTakenMillis,
            long lastDamageDealtMillis,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused,
            String environment,
            String bossEntityId,
            float biomeTemperature,
            String biomePrecipitation,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground,
            boolean nearSettlement,
            boolean raidActive,
            boolean inDanger,
            String dangerReason,
            Integer moonPhase,
            int visibleHostileCountWithin12,
            int countingAggroMobCount,
            List<CombatThreatMob> combatThreatMobs,
            float recentMobDamageHp) {
        this(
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
                environment,
                bossEntityId,
                biomeTemperature,
                biomePrecipitation,
                highAltitude,
                sheltered,
                deepUnderground,
                nearSettlement,
                raidActive,
                inDanger,
                dangerReason,
                moonPhase,
                visibleHostileCountWithin12,
                countingAggroMobCount,
                combatThreatMobs,
                recentMobDamageHp,
                -1L);
    }

    /**
     * Counting mobs for the threat table. When the gatherer did not supply a
     * list, synthesize basic mobs from {@link #countingAggroMobCount()}.
     *
     * @return counting threat mobs
     */
    public List<CombatThreatMob> resolvedCombatThreatMobs() {
        if (!combatThreatMobs.isEmpty()) {
            return combatThreatMobs;
        }
        if (countingAggroMobCount <= 0) {
            return List.of();
        }
        List<CombatThreatMob> synthesized = new ArrayList<>(countingAggroMobCount);
        for (int i = 1; i <= countingAggroMobCount; i++) {
            synthesized.add(CombatThreatMob.basic(i));
        }
        return List.copyOf(synthesized);
    }

    /**
     * Returns true when a hostile is within {@code maxDistance} blocks.
     *
     * @param maxDistance inclusive distance in blocks
     * @return true when a nearby hostile is inside the radius
     */
    public boolean hostileWithin(double maxDistance) {
        return nearbyHostileCount > 0 && nearestHostileDistance <= maxDistance;
    }

    /**
     * Returns true when at least {@code minimum} visible Enemy mobs are within
     * 12 blocks.
     *
     * @param minimum required visible count
     * @return true when the visible close count meets the minimum
     */
    public boolean visibleHostilesWithin12(int minimum) {
        return visibleHostileCountWithin12 >= minimum;
    }

    /**
     * Returns true when at least one mob currently counts as engaged aggro.
     *
     * @return true when counting aggro is present
     */
    public boolean countingAggroPresent() {
        return countingAggroMobCount > 0;
    }

    /**
     * Returns true when cancel-eligible combat damage was traded recently.
     *
     * @param nowMillis    current clock millis
     * @param windowMillis inclusive damage window
     * @return true when combat damage is inside the window
     */
    public boolean combatDamageWithin(long nowMillis, long windowMillis) {
        if (lastCombatDamageMillis < 0L) {
            return false;
        }
        long age = nowMillis - lastCombatDamageMillis;
        return age >= 0L && age <= windowMillis;
    }

    /**
     * Returns true when a client-safe boss signal is present.
     *
     * @return true when a boss bar is visible or a boss entity is nearby
     */
    public boolean bossSignalPresent() {
        return bossBarVisible || nearbyBossEntity;
    }

    private static String requireText(String value, String name) {
        Objects.requireNonNull(value, name + " cannot be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
        return value;
    }
}
