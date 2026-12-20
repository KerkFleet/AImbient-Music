package com.kerkfleet.aimbientmusic.strategy.context;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.strategy.validation.StrategyConfiguration;

/**
 * Basic implementation of combat detection strategy.
 * 
 * This strategy implements the exact 3-rule combat detection system from
 * Algorithm.md
 * using configurable thresholds. The combat detection follows these rules:
 * 
 * Rule 1: 5+ mobs targeting = IMMEDIATE COMBAT
 * Rule 2: 3-4 mobs targeting + (weapon out OR damage taken) = COMBAT
 * Rule 3: 1-2 mobs targeting + multiple damage exchanges = COMBAT
 * 
 * Additional considerations:
 * - Boss proximity triggers heightened combat state
 * - Time windows for damage exchange tracking
 * - Configurable thresholds for all rules
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class CombatDetectionStrategy implements ICombatDetectionStrategy {

    private static final Logger LOGGER = LogManager.getLogger(CombatDetectionStrategy.class);

    /**
     * Combat intensity levels.
     */
    public enum CombatIntensity {
        NONE("No combat detected"),
        LOW("Light combat engagement"),
        MODERATE("Active combat"),
        HIGH("Intense combat"),
        BOSS("Boss encounter");

        private final String description;

        CombatIntensity(String description) {
            this.description = description;
        }

        public String getDescription() {
            return description;
        }
    }

    private final IConfigurationManager configManager;
    private final StrategyConfiguration strategyConfig;

    /**
     * Creates a new CombatDetectionStrategy.
     * 
     * @param configManager configuration manager for accessing combat detection
     *                      settings
     */
    public CombatDetectionStrategy(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.strategyConfig = createStrategyConfiguration();
    }

    @Override
    public CombatDetectionResult interpretContext(IGameState gameState) {
        LOGGER.debug("Detecting combat status for state: {}", gameState);

        try {
            if (!canInterpret(gameState)) {
                throw new ContextInterpretationException(
                        "Cannot interpret combat status from game state: " + gameState);
            }

            // Gather combat-related data
            int mobsTargeting = gameState.getMobsTargetingPlayer();
            List<String> nearbyBosses = gameState.getNearbyBossEntities();
            long timeSinceLastDamage = gameState.getTimeSinceLastDamage();
            String mainHandItem = gameState.getMainHandItem();

            // Apply combat detection rules
            CombatDetectionResult result = evaluateCombatRules(
                    mobsTargeting, nearbyBosses, timeSinceLastDamage, mainHandItem, gameState);

            LOGGER.debug("Combat detection result: {}", result.getSummary());
            return result;

        } catch (Exception e) {
            LOGGER.error("Error detecting combat status: {}", e.getMessage(), e);
            throw new ContextInterpretationException("Combat detection failed", e);
        }
    }

    public boolean isInCombat(IGameState gameState) {
        try {
            CombatDetectionResult result = interpretContext(gameState);
            return result.isInCombat();
        } catch (Exception e) {
            LOGGER.warn("Error checking combat status, defaulting to false: {}", e.getMessage());
            return false;
        }
    }

    public CombatIntensity getCombatIntensity(IGameState gameState) {
        try {
            CombatDetectionResult result = interpretContext(gameState);
            float intensity = result.getCombatIntensity();
            if (intensity == 0.0f) {
                return CombatIntensity.NONE;
            }
            if (intensity <= 0.3f) {
                return CombatIntensity.LOW;
            }
            if (intensity <= 0.6f) {
                return CombatIntensity.MODERATE;
            }
            if (intensity <= 0.9f) {
                return CombatIntensity.HIGH;
            }
            return CombatIntensity.BOSS;
        } catch (Exception e) {
            LOGGER.warn("Error determining combat intensity, defaulting to NONE: {}", e.getMessage());
            return CombatIntensity.NONE;
        }
    }

    public boolean isBossEncounter(IGameState gameState) {
        try {
            List<String> nearbyBosses = gameState.getNearbyBossEntities();
            if (nearbyBosses == null || nearbyBosses.isEmpty()) {
                return false;
            }

            // Boss proximity is already filtered by IGameState using the configured radius
            // Any boss in the list is guaranteed to be within the configured proximity
            // radius
            return !nearbyBosses.isEmpty();

        } catch (Exception e) {
            LOGGER.warn("Error checking boss encounter status: {}", e.getMessage());
            return false;
        }
    }

    public String[] getTriggeredRules(IGameState gameState) {
        List<String> triggeredRules = new ArrayList<>();

        try {
            int mobsTargeting = gameState.getMobsTargetingPlayer();
            long timeSinceLastDamage = gameState.getTimeSinceLastDamage();
            String mainHandItem = gameState.getMainHandItem();

            // Load configuration thresholds
            int rule1Threshold = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE1_MOB_COUNT_THRESHOLD);
            int rule2Min = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE2_MIN_MOB_COUNT);
            int rule2Max = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE2_MAX_MOB_COUNT);
            int rule3Min = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE3_MIN_MOB_COUNT);
            int rule3Max = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE3_MAX_MOB_COUNT);
            double damageTimeWindow = configManager
                    .getConfig(MusicConfigDefaults.CombatDetection.DAMAGE_EXCHANGE_TIME_WINDOW_SECONDS);

            // Check Rule 1: 5+ mobs targeting = IMMEDIATE COMBAT
            if (mobsTargeting >= rule1Threshold) {
                triggeredRules.add("rule1_immediate_combat");
            }

            // Check Rule 2: 3-4 mobs targeting + (weapon out OR damage taken) = COMBAT
            if (mobsTargeting >= rule2Min && mobsTargeting <= rule2Max) {
                boolean hasWeapon = isWeaponEquipped(mainHandItem);
                boolean recentDamage = timeSinceLastDamage >= 0 && timeSinceLastDamage < (damageTimeWindow * 1000);

                if (hasWeapon || recentDamage) {
                    triggeredRules.add("rule2_moderate_combat");
                }
            }

            // Check Rule 3: 1-2 mobs targeting + damage given and taken = COMBAT
            if (mobsTargeting >= rule3Min && mobsTargeting <= rule3Max
                    && hasMultipleDamageExchanges(gameState)) {
                triggeredRules.add("rule3_light_combat");
            }

            // Check boss encounter
            if (isBossEncounter(gameState)) {
                triggeredRules.add("boss_encounter");
            }

        } catch (Exception e) {
            LOGGER.warn("Error determining triggered combat rules: {}", e.getMessage());
        }

        return triggeredRules.toArray(new String[0]);
    }

    @Override
    public boolean canInterpret(IGameState gameState) {
        if (gameState == null) {
            return false;
        }

        // Basic validation - we need mob targeting information at minimum
        return gameState.getMobsTargetingPlayer() >= 0;
    }

    @Override
    public StrategyConfiguration getConfiguration() {
        return strategyConfig;
    }

    /**
     * Evaluates all combat rules and returns a comprehensive result.
     */
    private CombatDetectionResult evaluateCombatRules(int mobsTargeting, List<String> nearbyBosses,
            long timeSinceLastDamage, String mainHandItem,
            IGameState gameState) {

        // Check for boss encounter first (highest priority)
        if (nearbyBosses != null && !nearbyBosses.isEmpty()) {
            return new CombatDetectionResult(
                    true,
                    true,
                    CombatDetectionResult.CombatType.BOSS,
                    "boss",
                    0,
                    0,
                    nearbyBosses,
                    false,
                    false,
                    0,
                    "Boss combat: " + String.join(", ", nearbyBosses),
                    System.currentTimeMillis());
        }

        // Load configuration
        int rule1Threshold = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE1_MOB_COUNT_THRESHOLD);
        int rule2Min = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE2_MIN_MOB_COUNT);
        int rule2Max = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE2_MAX_MOB_COUNT);
        int rule3Min = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE3_MIN_MOB_COUNT);
        int rule3Max = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE3_MAX_MOB_COUNT);
        double damageTimeWindow = configManager
                .getConfig(MusicConfigDefaults.CombatDetection.DAMAGE_EXCHANGE_TIME_WINDOW_SECONDS);

        // Rule 1: 5+ mobs targeting = IMMEDIATE COMBAT
        if (mobsTargeting >= rule1Threshold) {
            return new CombatDetectionResult(
                    true,
                    false,
                    CombatDetectionResult.CombatType.NORMAL,
                    "rule1",
                    mobsTargeting,
                    mobsTargeting,
                    List.of(),
                    isWeaponEquipped(mainHandItem),
                    timeSinceLastDamage < damageTimeWindow * 1000,
                    0,
                    "High intensity combat with multiple hostiles",
                    System.currentTimeMillis());
        }

        // Rule 2: 3-4 mobs targeting + (weapon out OR damage taken) = COMBAT
        if (mobsTargeting >= rule2Min && mobsTargeting <= rule2Max) {
            boolean hasWeapon = isWeaponEquipped(mainHandItem);
            boolean recentDamage = timeSinceLastDamage >= 0 && timeSinceLastDamage < (damageTimeWindow * 1000);

            if (hasWeapon || recentDamage) {
                List<String> rules = new ArrayList<>();
                rules.add("rule2_moderate_combat");
                if (hasWeapon) {
                    rules.add("weapon_equipped");
                }
                if (recentDamage) {
                    rules.add("recent_damage");
                }

                return new CombatDetectionResult(
                        true,
                        false,
                        CombatDetectionResult.CombatType.NORMAL,
                        "rule2",
                        mobsTargeting,
                        mobsTargeting,
                        List.of(),
                        hasWeapon,
                        recentDamage,
                        0,
                        "Moderate combat with " + (hasWeapon ? "weapon ready" : "recent damage"),
                        System.currentTimeMillis());
            }
        }

        // Rule 3: 1-2 mobs targeting + damage given and taken = COMBAT
        if (mobsTargeting >= rule3Min && mobsTargeting <= rule3Max && hasMultipleDamageExchanges(gameState)) {
            return new CombatDetectionResult(
                    true,
                    false,
                    CombatDetectionResult.CombatType.NORMAL,
                    "rule3",
                    mobsTargeting,
                    mobsTargeting,
                    List.of(),
                    isWeaponEquipped(mainHandItem),
                    true,
                    configInt(MusicConfigDefaults.CombatDetection.DAMAGE_EXCHANGE_COUNT_THRESHOLD),
                    "Light combat engagement",
                    System.currentTimeMillis());
        }

        // No combat detected
        return new CombatDetectionResult(
                false,
                false,
                CombatDetectionResult.CombatType.NONE,
                null,
                mobsTargeting,
                mobsTargeting,
                List.of(),
                isWeaponEquipped(mainHandItem),
                false,
                0,
                "Peaceful environment",
                System.currentTimeMillis());
    }

    /**
     * Checks if the given item is considered a weapon.
     */
    private boolean isWeaponEquipped(String mainHandItem) {
        if (mainHandItem == null || mainHandItem.isEmpty()) {
            return false;
        }

        String item = mainHandItem.toLowerCase(Locale.ROOT);
        int colon = item.lastIndexOf(':');
        String path = colon >= 0 ? item.substring(colon + 1) : item;
        for (String token : path.split("_")) {
            if ("sword".equals(token) || "bow".equals(token) || "crossbow".equals(token)
                    || "trident".equals(token) || "axe".equals(token) || "mace".equals(token)) {
                return true;
            }
        }
        return false;
    }

    private int configInt(com.kerkfleet.aimbientmusic.configuration.ConfigPath<Integer> path) {
        Integer value = configManager.getConfig(path);
        if (value != null) {
            return value;
        }
        Integer fallback = path.getDefaultValue();
        return fallback != null ? fallback : 0;
    }

    // Interface method implementations

    @Override
    public boolean isRule1Combat(IGameState gameState) {
        try {
            int mobsTargeting = gameState.getMobsTargetingPlayer();
            int threshold = getRule1MobCountThreshold();
            return mobsTargeting >= threshold;
        } catch (Exception e) {
            LOGGER.warn("Error checking Rule 1 combat: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public boolean isRule2Combat(IGameState gameState) {
        try {
            int mobsTargeting = gameState.getMobsTargetingPlayer();
            int[] range = getRule2MobCountRange();
            boolean inRange = mobsTargeting >= range[0] && mobsTargeting <= range[1];
            boolean hasWeapon = hasWeaponEquipped(gameState);
            boolean hasDamage = hasRecentDamage(gameState);
            return inRange && (hasWeapon || hasDamage);
        } catch (Exception e) {
            LOGGER.warn("Error checking Rule 2 combat: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public boolean isRule3Combat(IGameState gameState) {
        try {
            int mobsTargeting = gameState.getMobsTargetingPlayer();
            int[] range = getRule3MobCountRange();
            boolean inRange = mobsTargeting >= range[0] && mobsTargeting <= range[1];
            boolean hasExchanges = hasMultipleDamageExchanges(gameState);
            return inRange && hasExchanges;
        } catch (Exception e) {
            LOGGER.warn("Error checking Rule 3 combat: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public boolean isBossCombat(IGameState gameState) {
        return isBossEncounter(gameState);
    }

    @Override
    public boolean hasWeaponEquipped(IGameState gameState) {
        try {
            String mainHandItem = gameState.getMainHandItem();
            return isWeaponEquipped(mainHandItem);
        } catch (Exception e) {
            LOGGER.warn("Error checking weapon equipped: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public boolean hasRecentDamage(IGameState gameState) {
        try {
            long timeSinceLastDamage = gameState.getTimeSinceLastDamage();
            long timeWindow = getRecentDamageTimeWindow();
            return timeSinceLastDamage >= 0 && timeSinceLastDamage <= timeWindow;
        } catch (Exception e) {
            LOGGER.warn("Error checking recent damage: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public boolean hasMultipleDamageExchanges(IGameState gameState) {
        try {
            // For now, use a simple heuristic based on recent damage and attack timing
            long timeSinceLastDamage = gameState.getTimeSinceLastDamage();
            long timeSinceLastAttack = gameState.getTimeSinceLastAttack();
            long timeWindow = getRecentDamageTimeWindow();

            // Consider it multiple exchanges if both damage and attack happened recently
            boolean recentDamage = timeSinceLastDamage >= 0 && timeSinceLastDamage <= timeWindow;
            boolean recentAttack = timeSinceLastAttack >= 0 && timeSinceLastAttack <= timeWindow;

            return recentDamage && recentAttack;
        } catch (Exception e) {
            LOGGER.warn("Error checking damage exchanges: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public int getRule1MobCountThreshold() {
        return configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE1_MOB_COUNT_THRESHOLD);
    }

    @Override
    public int[] getRule2MobCountRange() {
        int min = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE2_MIN_MOB_COUNT);
        int max = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE2_MAX_MOB_COUNT);
        return new int[] { min, max };
    }

    @Override
    public int[] getRule3MobCountRange() {
        int min = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE3_MIN_MOB_COUNT);
        int max = configManager.getConfig(MusicConfigDefaults.CombatDetection.RULE3_MAX_MOB_COUNT);
        return new int[] { min, max };
    }

    @Override
    public long getRecentDamageTimeWindow() {
        double seconds = configManager
                .getConfig(MusicConfigDefaults.CombatDetection.DAMAGE_EXCHANGE_TIME_WINDOW_SECONDS);
        return (long) (seconds * 1000); // Convert to milliseconds
    }

    @Override
    public int getMinimumDamageExchanges() {
        return configManager.getConfig(MusicConfigDefaults.CombatDetection.DAMAGE_EXCHANGE_COUNT_THRESHOLD);
    }

    @Override
    public double getBossProximityRadius() {
        return configManager.getConfig(MusicConfigDefaults.CombatDetection.BOSS_PROXIMITY_RADIUS_BLOCKS);
    }

    @Override
    public boolean isCombatDetectionEnabled() {
        return configManager.getConfig(MusicConfigDefaults.CombatDetection.ENABLED);
    }

    @Override
    public float getCombatSensitivity() {
        return configManager.getConfig(MusicConfigDefaults.CombatDetection.SENSITIVITY);
    }

    @Override
    public String getStrategyName() {
        return "CombatDetectionStrategy";
    }

    @Override
    public String getDescription() {
        return "Implements 3-rule combat detection system with configurable thresholds";
    }

    /**
     * Creates the strategy configuration metadata.
     */
    private StrategyConfiguration createStrategyConfiguration() {
        return StrategyConfiguration.builder()
                .withName("CombatDetectionStrategy")
                .withDescription("Implements 3-rule combat detection system with configurable thresholds")
                .withVersion("1.0.0")
                .withRequiredSettings(
                        MusicConfigDefaults.CombatDetection.RULE1_MOB_COUNT_THRESHOLD.getPath(),
                        MusicConfigDefaults.CombatDetection.RULE2_MIN_MOB_COUNT.getPath(),
                        MusicConfigDefaults.CombatDetection.RULE2_MAX_MOB_COUNT.getPath(),
                        MusicConfigDefaults.CombatDetection.RULE3_MIN_MOB_COUNT.getPath(),
                        MusicConfigDefaults.CombatDetection.RULE3_MAX_MOB_COUNT.getPath(),
                        MusicConfigDefaults.CombatDetection.DAMAGE_EXCHANGE_COUNT_THRESHOLD.getPath(),
                        MusicConfigDefaults.CombatDetection.DAMAGE_EXCHANGE_TIME_WINDOW_SECONDS.getPath(),
                        MusicConfigDefaults.CombatDetection.BOSS_PROXIMITY_RADIUS_BLOCKS.getPath())
                .build();
    }
}
