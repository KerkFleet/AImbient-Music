package com.kerkfleet.aimbientmusic.client.trigger;

import java.util.List;
import java.util.Set;

import com.kerkfleet.aimbientmusic.core.trigger.CombatThreatMob;
import com.kerkfleet.aimbientmusic.core.trigger.StructureSighting;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Client-safe values used to build a {@code ContextSnapshot}. Tests supply
 * fakes of this record; the Minecraft source fills it from the gatherer.
 *
 * @param playerAndLevelPresent false when the adapter must not tick
 * @param dimension             dimension id
 * @param biomeId               biome id
 * @param biomeTags             biome tags
 * @param y                     player Y
 * @param skyLight              sky light 0-15
 * @param canSeeSky             sky visibility
 * @param underground           underground flag
 * @param gameTime              day time ticks
 * @param raining               rain flag
 * @param thundering            thunder flag
 * @param biomeTemperature      biome temperature
 * @param activity              activity label
 * @param elytraFlying          Elytra fall-flying
 * @param mounted               riding a vehicle
 * @param health                current health
 * @param maxHealth             maximum health
 * @param timeSinceLastDamage   millis since last damage taken, or negative
 * @param timeSinceLastAttack   millis since last damage dealt, or negative
 * @param nearbyHostileCount    nearby hostile count
 * @param nearestHostileDistance nearest hostile distance, or infinity
 * @param bossBarVisible        visible boss bar
 * @param nearbyBossEntity      nearby dragon, wither, or warden
 * @param structures            structure sightings with origin chunks
 * @param structureDataAvailable true when structure data could be read
 * @param paused                client paused, including lost-focus pause
 * @param environment           {@code SURFACE}, {@code CAVE}, or {@code UNDERWATER}
 * @param bossEntityId          nearest boss entity type id, or empty
 * @param biomePrecipitation    {@code none}, {@code rain}, {@code snow}, or empty
 * @param highAltitude          high-altitude flag
 * @param sheltered             sheltered flag
 * @param deepUnderground       deep-underground flag
 * @param nearbyVillagerCount   villagers in the nearby-entity loop
 * @param raidActive            visible raid boss bar
 * @param eyesInWater           eyes underwater
 * @param airSupply             remaining air ticks
 * @param onFire                on-fire flag
 * @param freezing              freezing in powder snow
 * @param moonPhase             {@code level.getMoonPhase()} value
 * @param visibleHostileCountWithin12 visible Enemy count within 12 blocks
 * @param countingAggroMobCount       counting engaged-aggro mob count
 * @param combatThreatMobs            counting mobs for the threat table
 * @param recentMobDamageHp           mob damage taken within 5 s
 * @param timeSinceLastCombatDamage   millis since cancel-eligible combat damage, or negative
 */
public record RawClientObservation(
        boolean playerAndLevelPresent,
        String dimension,
        String biomeId,
        Set<String> biomeTags,
        int y,
        int skyLight,
        boolean canSeeSky,
        boolean underground,
        long gameTime,
        boolean raining,
        boolean thundering,
        float biomeTemperature,
        String activity,
        boolean elytraFlying,
        boolean mounted,
        float health,
        float maxHealth,
        long timeSinceLastDamage,
        long timeSinceLastAttack,
        int nearbyHostileCount,
        double nearestHostileDistance,
        boolean bossBarVisible,
        boolean nearbyBossEntity,
        List<StructureSighting> structures,
        boolean structureDataAvailable,
        boolean paused,
        String environment,
        String bossEntityId,
        String biomePrecipitation,
        boolean highAltitude,
        boolean sheltered,
        boolean deepUnderground,
        int nearbyVillagerCount,
        boolean raidActive,
        boolean eyesInWater,
        int airSupply,
        boolean onFire,
        boolean freezing,
        int moonPhase,
        int visibleHostileCountWithin12,
        int countingAggroMobCount,
        List<CombatThreatMob> combatThreatMobs,
        float recentMobDamageHp,
        long timeSinceLastCombatDamage) {

    /**
     * Copies collections and fills safe defaults for missing identity fields.
     */
    public RawClientObservation {
        dimension = blankToUnknown(dimension);
        biomeId = blankToUnknown(biomeId);
        activity = blankToUnknown(activity);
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
        if (timeSinceLastCombatDamage < 0L) {
            timeSinceLastCombatDamage = -1L;
        }
        if (nearbyVillagerCount < 0) {
            nearbyVillagerCount = 0;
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
        if (airSupply < 0) {
            airSupply = 0;
        }
    }

    /**
     * Builds an observation with Phase 1c location fields at their defaults.
     */
    public RawClientObservation(
            boolean playerAndLevelPresent,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            long gameTime,
            boolean raining,
            boolean thundering,
            float biomeTemperature,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            long timeSinceLastDamage,
            long timeSinceLastAttack,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused) {
        this(
                playerAndLevelPresent,
                dimension,
                biomeId,
                biomeTags,
                y,
                skyLight,
                canSeeSky,
                underground,
                gameTime,
                raining,
                thundering,
                biomeTemperature,
                activity,
                elytraFlying,
                mounted,
                health,
                20.0f,
                timeSinceLastDamage,
                timeSinceLastAttack,
                nearbyHostileCount,
                nearestHostileDistance,
                bossBarVisible,
                nearbyBossEntity,
                structures,
                structureDataAvailable,
                paused,
                ContextFingerprint.defaultEnvironment(underground, activity),
                "",
                "",
                false,
                false,
                false);
    }

    /**
     * Builds an observation with settlement, raid, danger, and moon fields at
     * their defaults.
     */
    public RawClientObservation(
            boolean playerAndLevelPresent,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            long gameTime,
            boolean raining,
            boolean thundering,
            float biomeTemperature,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            float maxHealth,
            long timeSinceLastDamage,
            long timeSinceLastAttack,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused,
            String environment,
            String bossEntityId,
            String biomePrecipitation,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground) {
        this(
                playerAndLevelPresent,
                dimension,
                biomeId,
                biomeTags,
                y,
                skyLight,
                canSeeSky,
                underground,
                gameTime,
                raining,
                thundering,
                biomeTemperature,
                activity,
                elytraFlying,
                mounted,
                health,
                maxHealth,
                timeSinceLastDamage,
                timeSinceLastAttack,
                nearbyHostileCount,
                nearestHostileDistance,
                bossBarVisible,
                nearbyBossEntity,
                structures,
                structureDataAvailable,
                paused,
                environment,
                bossEntityId,
                biomePrecipitation,
                highAltitude,
                sheltered,
                deepUnderground,
                0,
                false,
                false,
                300,
                false,
                false,
                0,
                0,
                0,
                List.of(),
                0.0f,
                -1L);
    }

    /**
     * Builds an observation with settlement defaults and a visible-hostile count.
     */
    public RawClientObservation(
            boolean playerAndLevelPresent,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            long gameTime,
            boolean raining,
            boolean thundering,
            float biomeTemperature,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            float maxHealth,
            long timeSinceLastDamage,
            long timeSinceLastAttack,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused,
            String environment,
            String bossEntityId,
            String biomePrecipitation,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground,
            int visibleHostileCountWithin12) {
        this(
                playerAndLevelPresent,
                dimension,
                biomeId,
                biomeTags,
                y,
                skyLight,
                canSeeSky,
                underground,
                gameTime,
                raining,
                thundering,
                biomeTemperature,
                activity,
                elytraFlying,
                mounted,
                health,
                maxHealth,
                timeSinceLastDamage,
                timeSinceLastAttack,
                nearbyHostileCount,
                nearestHostileDistance,
                bossBarVisible,
                nearbyBossEntity,
                structures,
                structureDataAvailable,
                paused,
                environment,
                bossEntityId,
                biomePrecipitation,
                highAltitude,
                sheltered,
                deepUnderground,
                0,
                false,
                false,
                300,
                false,
                false,
                0,
                visibleHostileCountWithin12,
                0,
                List.of(),
                0.0f,
                -1L);
    }

    /**
     * Builds an observation with settlement signals and a visible-hostile count.
     */
    public RawClientObservation(
            boolean playerAndLevelPresent,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            long gameTime,
            boolean raining,
            boolean thundering,
            float biomeTemperature,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            float maxHealth,
            long timeSinceLastDamage,
            long timeSinceLastAttack,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused,
            String environment,
            String bossEntityId,
            String biomePrecipitation,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground,
            int nearbyVillagerCount,
            boolean raidActive,
            boolean eyesInWater,
            int airSupply,
            boolean onFire,
            boolean freezing,
            int moonPhase,
            int visibleHostileCountWithin12) {
        this(
                playerAndLevelPresent,
                dimension,
                biomeId,
                biomeTags,
                y,
                skyLight,
                canSeeSky,
                underground,
                gameTime,
                raining,
                thundering,
                biomeTemperature,
                activity,
                elytraFlying,
                mounted,
                health,
                maxHealth,
                timeSinceLastDamage,
                timeSinceLastAttack,
                nearbyHostileCount,
                nearestHostileDistance,
                bossBarVisible,
                nearbyBossEntity,
                structures,
                structureDataAvailable,
                paused,
                environment,
                bossEntityId,
                biomePrecipitation,
                highAltitude,
                sheltered,
                deepUnderground,
                nearbyVillagerCount,
                raidActive,
                eyesInWater,
                airSupply,
                onFire,
                freezing,
                moonPhase,
                visibleHostileCountWithin12,
                0,
                List.of(),
                0.0f,
                -1L);
    }

    /**
     * Builds an observation with a visible-hostile count and counting-aggro count.
     */
    public RawClientObservation(
            boolean playerAndLevelPresent,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            long gameTime,
            boolean raining,
            boolean thundering,
            float biomeTemperature,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            float maxHealth,
            long timeSinceLastDamage,
            long timeSinceLastAttack,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused,
            String environment,
            String bossEntityId,
            String biomePrecipitation,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground,
            int visibleHostileCountWithin12,
            int countingAggroMobCount) {
        this(
                playerAndLevelPresent,
                dimension,
                biomeId,
                biomeTags,
                y,
                skyLight,
                canSeeSky,
                underground,
                gameTime,
                raining,
                thundering,
                biomeTemperature,
                activity,
                elytraFlying,
                mounted,
                health,
                maxHealth,
                timeSinceLastDamage,
                timeSinceLastAttack,
                nearbyHostileCount,
                nearestHostileDistance,
                bossBarVisible,
                nearbyBossEntity,
                structures,
                structureDataAvailable,
                paused,
                environment,
                bossEntityId,
                biomePrecipitation,
                highAltitude,
                sheltered,
                deepUnderground,
                0,
                false,
                false,
                300,
                false,
                false,
                0,
                visibleHostileCountWithin12,
                countingAggroMobCount,
                List.of(),
                0.0f,
                -1L);
    }

    /**
     * Builds an observation with threat rows and recent mob damage. Combat-damage
     * age defaults to none.
     */
    public RawClientObservation(
            boolean playerAndLevelPresent,
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            int y,
            int skyLight,
            boolean canSeeSky,
            boolean underground,
            long gameTime,
            boolean raining,
            boolean thundering,
            float biomeTemperature,
            String activity,
            boolean elytraFlying,
            boolean mounted,
            float health,
            float maxHealth,
            long timeSinceLastDamage,
            long timeSinceLastAttack,
            int nearbyHostileCount,
            double nearestHostileDistance,
            boolean bossBarVisible,
            boolean nearbyBossEntity,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean paused,
            String environment,
            String bossEntityId,
            String biomePrecipitation,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground,
            int nearbyVillagerCount,
            boolean raidActive,
            boolean eyesInWater,
            int airSupply,
            boolean onFire,
            boolean freezing,
            int moonPhase,
            int visibleHostileCountWithin12,
            int countingAggroMobCount,
            List<CombatThreatMob> combatThreatMobs,
            float recentMobDamageHp) {
        this(
                playerAndLevelPresent,
                dimension,
                biomeId,
                biomeTags,
                y,
                skyLight,
                canSeeSky,
                underground,
                gameTime,
                raining,
                thundering,
                biomeTemperature,
                activity,
                elytraFlying,
                mounted,
                health,
                maxHealth,
                timeSinceLastDamage,
                timeSinceLastAttack,
                nearbyHostileCount,
                nearestHostileDistance,
                bossBarVisible,
                nearbyBossEntity,
                structures,
                structureDataAvailable,
                paused,
                environment,
                bossEntityId,
                biomePrecipitation,
                highAltitude,
                sheltered,
                deepUnderground,
                nearbyVillagerCount,
                raidActive,
                eyesInWater,
                airSupply,
                onFire,
                freezing,
                moonPhase,
                visibleHostileCountWithin12,
                countingAggroMobCount,
                combatThreatMobs,
                recentMobDamageHp,
                -1L);
    }

    /**
     * Observation used when the player or level is missing.
     *
     * @return unavailable observation
     */
    public static RawClientObservation unavailable() {
        return new RawClientObservation(
                false,
                "unknown",
                "unknown",
                Set.of(),
                0,
                0,
                false,
                false,
                0L,
                false,
                false,
                0.0f,
                "idle",
                false,
                false,
                0.0f,
                -1L,
                -1L,
                0,
                Double.POSITIVE_INFINITY,
                false,
                false,
                List.of(),
                false,
                false);
    }

    private static String blankToUnknown(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value;
    }
}
