package com.kerkfleet.aimbientmusic.strategy.context;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.strategy.validation.StrategyConfiguration;

/**
 * Comprehensive activity detection strategy that analyzes multiple aspects
 * of game state to determine player activities.
 * 
 * This strategy uses a multi-factor approach to detect activities:
 * 1. Equipment analysis (main hand, off hand, armor)
 * 2. Movement and positioning analysis
 * 3. Environmental context (biome, structures, mobs)
 * 4. Player state (health, effects, etc.)
 * 
 * Activities are detected with confidence levels based on how many
 * supporting factors are present and how strong the evidence is.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ActivityDetectionStrategy implements IActivityDetectionStrategy {

    private static final Logger LOGGER = LogManager.getLogger(ActivityDetectionStrategy.class);

    // Activity names
    public static final String ACTIVITY_IDLE = "idle";
    public static final String ACTIVITY_MINING = "mining";
    public static final String ACTIVITY_FISHING = "fishing";
    public static final String ACTIVITY_BUILDING = "building";
    public static final String ACTIVITY_FARMING = "farming";
    public static final String ACTIVITY_EXPLORING = "exploring";
    public static final String ACTIVITY_SWIMMING = "swimming";
    public static final String ACTIVITY_FLYING = "flying";
    public static final String ACTIVITY_TRADING = "trading";
    public static final String ACTIVITY_CAVING = "caving";
    public static final String ACTIVITY_CLIMBING = "climbing";
    public static final String ACTIVITY_RAIDING = "raiding";
    public static final String ACTIVITY_SLEEPING = "sleeping";
    public static final String ACTIVITY_EATING = "eating";
    public static final String ACTIVITY_CRAFTING = "crafting";
    public static final String ACTIVITY_ENCHANTING = "enchanting";
    public static final String ACTIVITY_SMITHING = "smithing";
    public static final String ACTIVITY_BREWING = "brewing";
    public static final String ACTIVITY_RIDING = "riding";
    public static final String ACTIVITY_GLIDING = "gliding";

    private static final String[] SUPPORTED_ACTIVITIES = {
            ACTIVITY_IDLE, ACTIVITY_MINING, ACTIVITY_FISHING, ACTIVITY_BUILDING,
            ACTIVITY_FARMING, ACTIVITY_EXPLORING, ACTIVITY_SWIMMING, ACTIVITY_FLYING,
            ACTIVITY_TRADING, ACTIVITY_CAVING, ACTIVITY_CLIMBING, ACTIVITY_RAIDING,
            ACTIVITY_SLEEPING, ACTIVITY_EATING, ACTIVITY_CRAFTING, ACTIVITY_ENCHANTING,
            ACTIVITY_SMITHING, ACTIVITY_BREWING, ACTIVITY_RIDING, ACTIVITY_GLIDING
    };

    @Override
    public ActivityDetectionResult interpretContext(IGameState gameState) {
        return detectActivity(gameState);
    }

    @Override
    public ActivityDetectionResult detectActivity(IGameState gameState) {
        LOGGER.debug("Detecting activity for game state: {}", gameState.getStateHash());

        try {
            // Get all possible activities with their confidence levels
            List<ActivityCandidate> candidates = new ArrayList<>();

            // Check each activity type
            candidates.add(detectMining(gameState));
            candidates.add(detectFishing(gameState));
            candidates.add(detectBuilding(gameState));
            candidates.add(detectFarming(gameState));
            candidates.add(detectExploring(gameState));
            candidates.add(detectSwimming(gameState));
            candidates.add(detectFlying(gameState));
            candidates.add(detectTrading(gameState));
            candidates.add(detectCaving(gameState));
            candidates.add(detectClimbing(gameState));
            candidates.add(detectRaiding(gameState));
            candidates.add(detectSleeping(gameState));
            candidates.add(detectEating(gameState));
            candidates.add(detectCrafting(gameState));
            candidates.add(detectEnchanting(gameState));
            candidates.add(detectSmithing(gameState));
            candidates.add(detectBrewing(gameState));
            candidates.add(detectRiding(gameState));
            candidates.add(detectGliding(gameState));
            candidates.add(detectIdle(gameState));

            // Find the activity with highest confidence
            ActivityCandidate bestCandidate = candidates.stream()
                    .max((a, b) -> Double.compare(a.confidence, b.confidence))
                    .orElse(new ActivityCandidate(ACTIVITY_IDLE, 0.5, new String[0], new String[0]));

            LOGGER.debug("Detected activity: {} with confidence: {}",
                    bestCandidate.activity, bestCandidate.confidence);

            return new ActivityDetectionResult(
                    bestCandidate.activity,
                    bestCandidate.confidence,
                    bestCandidate.supportingEvidence,
                    bestCandidate.conflictingEvidence);

        } catch (RuntimeException e) {
            LOGGER.error("Error detecting activity: {}", e.getMessage(), e);
            return new ActivityDetectionResult(ACTIVITY_IDLE, 0.1);
        }
    }

    @Override
    public double getActivityConfidence(IGameState gameState, String activity) {
        ActivityDetectionResult result = detectActivity(gameState);
        return result.getActivity().equals(activity) ? result.getConfidence() : 0.0;
    }

    @Override
    public String[] getSupportedActivities() {
        return SUPPORTED_ACTIVITIES.clone();
    }

    @Override
    public boolean canDetectActivity(String activity) {
        return Arrays.asList(SUPPORTED_ACTIVITIES).contains(activity);
    }

    @Override
    public boolean canInterpret(IGameState gameState) {
        return gameState != null && gameState.isValid();
    }

    @Override
    public StrategyConfiguration getConfiguration() {
        return StrategyConfiguration.builder()
                .withName("ActivityDetectionStrategy")
                .withDescription("Multi-factor activity detection using equipment, movement, and environmental context")
                .withConfigurationSection("strategies.activity_detection")
                .withRequiredSettings("enabled")
                .withOptionalSettings("confidence_threshold", "activity_weights")
                .withVersion("1.0.0")
                .withThreadSafe(true)
                .build();
    }

    // === ACTIVITY DETECTION METHODS ===

    private ActivityCandidate detectMining(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Primary indicator: holding mining tool (max 0.35)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("pickaxe")) {
                if (itemLower.contains("netherite") || itemLower.contains("diamond")) {
                    supporting.add("holding advanced pickaxe");
                    confidence += 0.35;
                } else {
                    supporting.add("holding pickaxe");
                    confidence += 0.28;
                }
            } else if (itemLower.contains("shovel")) {
                supporting.add("holding shovel");
                confidence += 0.15;
            }
        }

        // Location indicators (max 0.25)
        if (gameState.getYLevel() < gameState.getSeaLevel()) {
            int depthBelowSea = gameState.getSeaLevel() - gameState.getYLevel();
            if (depthBelowSea > 40) {
                supporting.add("deep underground");
                confidence += 0.25;
            } else if (depthBelowSea > 20) {
                supporting.add("underground");
                confidence += 0.18;
            } else {
                supporting.add("below sea level");
                confidence += 0.10;
            }
        }

        // Environmental indicators (max 0.20)
        if (!gameState.canSeeSky()) {
            supporting.add("no sky visible");
            confidence += 0.12;
        }

        int lightLevel = gameState.getLightLevel();
        if (lightLevel < 4) {
            supporting.add("very dark");
            confidence += 0.08;
        } else if (lightLevel < 8) {
            supporting.add("low light");
            confidence += 0.05;
        }

        // Movement and state indicators (max 0.12)
        if (gameState.getMovementSpeed() < 0.03 && gameState.getMovementSpeed() > 0) {
            supporting.add("slow movement");
            confidence += 0.07;
        }

        if (gameState.isSneaking()) {
            supporting.add("sneaking (careful placement)");
            confidence += 0.05;
        }

        // Contextual support (max 0.08)
        String offHand = gameState.getOffHandItem();
        if (offHand != null && AsciiText.lower(offHand).contains("torch")) {
            supporting.add("torch in off-hand");
            confidence += 0.08;
        }

        // Check for conflicting evidence
        if (gameState.isSwimming()) {
            conflicting.add("swimming");
            confidence -= 0.30;
        }

        if (gameState.isFlying()) {
            conflicting.add("flying");
            confidence -= 0.25;
        }

        if (gameState.getNearbyPassiveMobCount() > 5) {
            conflicting.add("many passive mobs nearby");
            confidence -= 0.10;
        }

        return new ActivityCandidate(ACTIVITY_MINING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectFishing(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Primary indicator: holding fishing rod (max 0.50)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null && AsciiText.lower(mainHand).contains("fishing_rod")) {
            supporting.add("holding fishing rod");
            confidence += 0.50;
        }

        // Water biome indicators (max 0.25)
        Set<String> biomeTags = gameState.getBiomeTags();
        if (biomeTags.contains("minecraft:is_ocean")) {
            supporting.add("in ocean biome");
            confidence += 0.25;
        } else if (biomeTags.contains("minecraft:is_river")) {
            supporting.add("in river biome");
            confidence += 0.20;
        } else if (biomeTags.contains("minecraft:is_beach")) {
            supporting.add("at beach");
            confidence += 0.15;
        }

        // Altitude indicators (max 0.12)
        int yLevel = gameState.getYLevel();
        int seaLevel = gameState.getSeaLevel();
        if (yLevel >= seaLevel - 5 && yLevel <= seaLevel + 5) {
            supporting.add("at water level");
            confidence += 0.12;
        } else if (yLevel <= seaLevel + 10) {
            supporting.add("near sea level");
            confidence += 0.07;
        }

        // Player state indicators (max 0.13)
        if (gameState.getMovementSpeed() < 0.01) {
            supporting.add("stationary");
            confidence += 0.08;
        }

        if (gameState.isSneaking()) {
            supporting.add("sneaking (quiet approach)");
            confidence += 0.05;
        }

        // Check for conflicting evidence
        if (gameState.isSprinting()) {
            conflicting.add("sprinting");
            confidence -= 0.25;
        }

        if (gameState.isFlying()) {
            conflicting.add("flying");
            confidence -= 0.30;
        }

        if (gameState.getNearbyHostileMobCount() > 0) {
            conflicting.add("hostile mobs nearby");
            confidence -= 0.15;
        }

        if (!gameState.canSeeSky() && gameState.getYLevel() < gameState.getSeaLevel() - 10) {
            conflicting.add("deep underground");
            confidence -= 0.20;
        }

        return new ActivityCandidate(ACTIVITY_FISHING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectBuilding(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Primary indicator: holding building materials (max 0.40)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("concrete") || itemLower.contains("terracotta") ||
                    itemLower.contains("quartz") || itemLower.contains("prismarine")) {
                supporting.add("holding decorative block");
                confidence += 0.40;
            } else if (itemLower.contains("brick") || itemLower.contains("stone_brick") ||
                    itemLower.contains("planks")) {
                supporting.add("holding building block");
                confidence += 0.35;
            } else if (itemLower.contains("wood") || itemLower.contains("stone") ||
                    itemLower.contains("block")) {
                supporting.add("holding basic block");
                confidence += 0.25;
            }
        }

        // Player state indicators (max 0.30)
        if (gameState.isSneaking()) {
            supporting.add("sneaking (careful placement)");
            confidence += 0.22;
        }

        if (gameState.getMovementSpeed() < 0.02 && gameState.getMovementSpeed() > 0) {
            supporting.add("slow precise movement");
            confidence += 0.08;
        }

        // Location indicators (max 0.18)
        if (gameState.canSeeSky()) {
            supporting.add("above ground");
            confidence += 0.12;
        }

        int yLevel = gameState.getYLevel();
        if (yLevel > gameState.getSeaLevel() + 10) {
            supporting.add("building height");
            confidence += 0.06;
        }

        // Contextual support (max 0.12)
        String offHand = gameState.getOffHandItem();
        if (offHand != null) {
            String offHandLower = AsciiText.lower(offHand);
            if (offHandLower.contains("torch") || offHandLower.contains("lantern")) {
                supporting.add("light source in off-hand");
                confidence += 0.07;
            } else if (offHandLower.contains("block")) {
                supporting.add("block in off-hand");
                confidence += 0.05;
            }
        }

        // Check for conflicting evidence
        if (gameState.isSwimming()) {
            conflicting.add("swimming");
            confidence -= 0.35;
        }

        if (gameState.isFlying()) {
            conflicting.add("flying");
            confidence -= 0.20;
        }

        if (gameState.isSprinting()) {
            conflicting.add("sprinting");
            confidence -= 0.25;
        }

        if (gameState.getNearbyHostileMobCount() > 2) {
            conflicting.add("hostiles nearby");
            confidence -= 0.15;
        }

        return new ActivityCandidate(ACTIVITY_BUILDING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectFarming(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Primary indicator: farming tools and items (max 0.45)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("hoe")) {
                if (itemLower.contains("netherite") || itemLower.contains("diamond")) {
                    supporting.add("holding advanced hoe");
                    confidence += 0.45;
                } else {
                    supporting.add("holding hoe");
                    confidence += 0.38;
                }
            } else if (itemLower.contains("seed") || itemLower.contains("beetroot_seeds") ||
                    itemLower.contains("wheat_seeds")) {
                supporting.add("holding seeds");
                confidence += 0.35;
            } else if (itemLower.contains("wheat") || itemLower.contains("carrot") ||
                    itemLower.contains("potato") || itemLower.contains("beetroot")) {
                supporting.add("holding crops");
                confidence += 0.28;
            }
        }

        // Biome indicators (max 0.22)
        Set<String> biomeTags = gameState.getBiomeTags();
        if (biomeTags.contains("minecraft:is_plains")) {
            supporting.add("in plains biome");
            confidence += 0.22;
        } else if (biomeTags.contains("minecraft:is_forest")) {
            supporting.add("in forest biome");
            confidence += 0.15;
        } else if (biomeTags.contains("minecraft:is_savanna")) {
            supporting.add("in savanna biome");
            confidence += 0.12;
        }

        // Location and environmental indicators (max 0.18)
        if (gameState.canSeeSky()) {
            supporting.add("above ground");
            confidence += 0.10;
        }

        int yLevel = gameState.getYLevel();
        int seaLevel = gameState.getSeaLevel();
        if (yLevel >= seaLevel && yLevel <= seaLevel + 20) {
            supporting.add("at farmable altitude");
            confidence += 0.08;
        }

        // Player state indicators (max 0.15)
        if (gameState.getMovementSpeed() < 0.05 && gameState.getMovementSpeed() > 0) {
            supporting.add("slow methodical movement");
            confidence += 0.10;
        }

        if (gameState.isSneaking()) {
            supporting.add("sneaking");
            confidence += 0.05;
        }

        // Check for conflicting evidence
        if (gameState.isSwimming()) {
            conflicting.add("swimming");
            confidence -= 0.30;
        }

        if (gameState.isFlying()) {
            conflicting.add("flying");
            confidence -= 0.25;
        }

        if (gameState.getNearbyHostileMobCount() > 3) {
            conflicting.add("hostile mobs present");
            confidence -= 0.20;
        }

        if (gameState.getYLevel() < gameState.getSeaLevel() - 10) {
            conflicting.add("too deep underground");
            confidence -= 0.25;
        }

        return new ActivityCandidate(ACTIVITY_FARMING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectExploring(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Movement indicators (max 0.40)
        double movementSpeed = gameState.getMovementSpeed();
        if (gameState.isSprinting()) {
            supporting.add("sprinting");
            confidence += 0.30;
        } else if (movementSpeed > 0.15) {
            supporting.add("moving very fast");
            confidence += 0.25;
        } else if (movementSpeed > 0.08) {
            supporting.add("moving fast");
            confidence += 0.18;
        } else if (movementSpeed > 0.03) {
            supporting.add("moving steadily");
            confidence += 0.10;
        }

        // Exploration tools (max 0.25)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("map")) {
                supporting.add("holding map");
                confidence += 0.25;
            } else if (itemLower.contains("compass")) {
                supporting.add("holding compass");
                confidence += 0.20;
            } else if (itemLower.contains("spyglass")) {
                supporting.add("holding spyglass");
                confidence += 0.18;
            }
        }

        // Environmental context (max 0.20)
        if (gameState.canSeeSky()) {
            supporting.add("above ground");
            confidence += 0.15;
        }

        int lightLevel = gameState.getLightLevel();
        if (lightLevel > 10) {
            supporting.add("good visibility");
            confidence += 0.05;
        }

        // Contextual indicators (max 0.15)
        if (gameState.getNearbyStructures().isEmpty()) {
            supporting.add("no structures nearby");
            confidence += 0.08;
        }

        if (gameState.getNearbyPassiveMobCount() > 0 && gameState.getNearbyHostileMobCount() == 0) {
            supporting.add("peaceful environment");
            confidence += 0.07;
        }

        // Check for conflicting evidence
        if (gameState.isSneaking()) {
            conflicting.add("sneaking");
            confidence -= 0.25;
        }

        if (gameState.isSwimming()) {
            conflicting.add("swimming");
            confidence -= 0.20;
        }

        if (movementSpeed < 0.01) {
            conflicting.add("not moving");
            confidence -= 0.30;
        }

        if (gameState.getNearbyHostileMobCount() > 2) {
            conflicting.add("hostiles nearby");
            confidence -= 0.15;
        }

        return new ActivityCandidate(ACTIVITY_EXPLORING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectSwimming(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Primary indicator: swimming state (max 0.65)
        if (gameState.isSwimming()) {
            supporting.add("swimming state");
            confidence += 0.65;
        }

        // Environmental context (max 0.20)
        Set<String> biomeTags = gameState.getBiomeTags();
        if (biomeTags.contains("minecraft:is_ocean")) {
            supporting.add("in ocean");
            confidence += 0.12;
        } else if (biomeTags.contains("minecraft:is_river")) {
            supporting.add("in river");
            confidence += 0.10;
        } else if (biomeTags.contains("minecraft:is_beach")) {
            supporting.add("near water");
            confidence += 0.08;
        }

        // Equipment indicators (max 0.15)
        List<String> armor = gameState.getArmorItems();
        boolean hasAquaArmor = armor.stream()
                .anyMatch(item -> item != null && AsciiText.lower(item).contains("turtle"));
        if (hasAquaArmor) {
            supporting.add("wearing aquatic gear");
            confidence += 0.10;
        }

        String mainHand = gameState.getMainHandItem();
        if (mainHand != null && AsciiText.lower(mainHand).contains("trident")) {
            supporting.add("holding trident");
            confidence += 0.05;
        }

        // Check for conflicting evidence
        if (gameState.isFlying()) {
            conflicting.add("flying");
            confidence -= 0.40;
        }

        if (gameState.canSeeSky() && gameState.getYLevel() > gameState.getSeaLevel() + 10) {
            conflicting.add("high above sea level");
            confidence -= 0.30;
        }

        return new ActivityCandidate(ACTIVITY_SWIMMING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectFlying(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Primary indicator: flying state (max 0.60)
        if (gameState.isFlying()) {
            supporting.add("flying state");
            confidence += 0.60;
        }

        // Altitude indicators (max 0.22)
        int yLevel = gameState.getYLevel();
        int seaLevel = gameState.getSeaLevel();
        if (yLevel > seaLevel + 100) {
            supporting.add("very high altitude");
            confidence += 0.22;
        } else if (yLevel > seaLevel + 50) {
            supporting.add("high altitude");
            confidence += 0.15;
        } else if (yLevel > seaLevel + 20) {
            supporting.add("elevated altitude");
            confidence += 0.08;
        }

        // Sky visibility (max 0.10)
        if (gameState.canSeeSky()) {
            supporting.add("can see sky");
            confidence += 0.10;
        }

        // Movement context (max 0.08)
        if (gameState.getMovementSpeed() > 0.15) {
            supporting.add("moving fast");
            confidence += 0.08;
        }

        // Check for conflicting evidence
        if (gameState.isSwimming()) {
            conflicting.add("swimming");
            confidence -= 0.45;
        }

        if (yLevel < seaLevel) {
            conflicting.add("below sea level");
            confidence -= 0.35;
        }

        if (!gameState.canSeeSky() && yLevel < seaLevel - 10) {
            conflicting.add("deep underground");
            confidence -= 0.40;
        }

        return new ActivityCandidate(ACTIVITY_FLYING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectTrading(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Structure indicators (max 0.50)
        List<String> structures = gameState.getNearbyStructures();
        if (structures.contains("minecraft:village")) {
            double distance = gameState.getDistanceToNearestStructure();
            if (distance >= 0 && distance < 10) {
                supporting.add("in village");
                confidence += 0.50;
            } else if (distance < 30) {
                supporting.add("near village");
                confidence += 0.35;
            } else {
                supporting.add("close to village");
                confidence += 0.22;
            }
        }

        // Mob indicators (max 0.30)
        int passiveMobs = gameState.getNearbyPassiveMobCount();
        if (passiveMobs >= 5) {
            supporting.add("many villagers nearby");
            confidence += 0.30;
        } else if (passiveMobs >= 2) {
            supporting.add("villagers nearby");
            confidence += 0.20;
        } else if (passiveMobs > 0) {
            supporting.add("near passive mobs");
            confidence += 0.12;
        }

        // Player state indicators (max 0.12)
        if (gameState.getMovementSpeed() < 0.05) {
            supporting.add("slow or stationary");
            confidence += 0.08;
        }

        if (gameState.isSneaking()) {
            supporting.add("sneaking");
            confidence += 0.04;
        }

        // Trading items (max 0.08)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null && AsciiText.lower(mainHand).contains("emerald")) {
            supporting.add("holding emerald");
            confidence += 0.08;
        }

        // Check for conflicting evidence
        if (gameState.isSprinting()) {
            conflicting.add("sprinting");
            confidence -= 0.25;
        }

        if (gameState.getNearbyHostileMobCount() > 2) {
            conflicting.add("hostile environment");
            confidence -= 0.30;
        }

        if (gameState.isSwimming() || gameState.isFlying()) {
            conflicting.add("not on ground");
            confidence -= 0.20;
        }

        return new ActivityCandidate(ACTIVITY_TRADING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectCaving(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Primary indicator: underground without sky (max 0.35)
        if (!gameState.canSeeSky() && gameState.getYLevel() < gameState.getSeaLevel()) {
            int depth = gameState.getSeaLevel() - gameState.getYLevel();
            if (depth > 40) {
                supporting.add("deep in caves");
                confidence += 0.35;
            } else if (depth > 20) {
                supporting.add("underground exploring");
                confidence += 0.28;
            } else {
                supporting.add("underground");
                confidence += 0.20;
            }
        }

        // Light level indicators (max 0.25)
        int lightLevel = gameState.getLightLevel();
        if (lightLevel < 4) {
            supporting.add("very dark environment");
            confidence += 0.25;
        } else if (lightLevel < 8) {
            supporting.add("low light");
            confidence += 0.18;
        } else if (lightLevel < 12) {
            supporting.add("dim lighting");
            confidence += 0.10;
        }

        // Equipment indicators (max 0.22)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("torch") || itemLower.contains("lantern")) {
                supporting.add("holding light source");
                confidence += 0.15;
            } else if (itemLower.contains("pickaxe")) {
                supporting.add("holding mining tool");
                confidence += 0.07;
            }
        }

        // Movement and context (max 0.18)
        if (gameState.getMovementSpeed() > 0.05 && gameState.getMovementSpeed() < 0.12) {
            supporting.add("careful movement");
            confidence += 0.10;
        }

        if (gameState.getNearbyHostileMobCount() > 0 && gameState.getNearbyHostileMobCount() < 4) {
            supporting.add("hostile mobs in cave");
            confidence += 0.08;
        }

        // Check for conflicting evidence
        if (gameState.isSwimming()) {
            conflicting.add("swimming");
            confidence -= 0.30;
        }

        if (gameState.isFlying()) {
            conflicting.add("flying");
            confidence -= 0.35;
        }

        if (gameState.canSeeSky()) {
            conflicting.add("can see sky");
            confidence -= 0.40;
        }

        if (gameState.getYLevel() > gameState.getSeaLevel() + 10) {
            conflicting.add("above ground");
            confidence -= 0.35;
        }

        return new ActivityCandidate(ACTIVITY_CAVING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectClimbing(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Equipment indicators (max 0.40)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("ladder")) {
                supporting.add("holding ladder");
                confidence += 0.40;
            } else if (itemLower.contains("vine")) {
                supporting.add("holding vines");
                confidence += 0.35;
            } else if (itemLower.contains("scaffolding")) {
                supporting.add("holding scaffolding");
                confidence += 0.30;
            }
        }

        // Altitude indicators (max 0.30)
        int yLevel = gameState.getYLevel();
        int seaLevel = gameState.getSeaLevel();
        if (yLevel > seaLevel + 50) {
            supporting.add("very high altitude");
            confidence += 0.30;
        } else if (yLevel > seaLevel + 30) {
            supporting.add("high altitude");
            confidence += 0.22;
        } else if (yLevel > seaLevel + 15) {
            supporting.add("elevated position");
            confidence += 0.15;
        }

        // Biome context (max 0.18)
        Set<String> biomeTags = gameState.getBiomeTags();
        if (biomeTags.contains("minecraft:is_mountain") || biomeTags.contains("minecraft:is_hill")) {
            supporting.add("in mountainous terrain");
            confidence += 0.18;
        }

        // Movement indicators (max 0.12)
        double movementSpeed = gameState.getMovementSpeed();
        if (movementSpeed > 0 && movementSpeed < 0.05) {
            supporting.add("slow vertical movement");
            confidence += 0.12;
        }

        // Check for conflicting evidence
        if (gameState.isFlying()) {
            conflicting.add("flying");
            confidence -= 0.45;
        }

        if (gameState.isSwimming()) {
            conflicting.add("swimming");
            confidence -= 0.35;
        }

        if (gameState.isSprinting()) {
            conflicting.add("sprinting");
            confidence -= 0.25;
        }

        if (yLevel < seaLevel) {
            conflicting.add("below sea level");
            confidence -= 0.30;
        }

        return new ActivityCandidate(ACTIVITY_CLIMBING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectRaiding(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Structure indicators (max 0.45)
        List<String> structures = gameState.getNearbyStructures();
        if (structures.contains("minecraft:pillager_outpost")) {
            supporting.add("at pillager outpost");
            confidence += 0.45;
        } else if (structures.contains("minecraft:bastion_remnant")) {
            supporting.add("at bastion remnant");
            confidence += 0.42;
        } else if (structures.contains("minecraft:fortress")) {
            supporting.add("at fortress");
            confidence += 0.38;
        } else if (structures.contains("minecraft:stronghold")) {
            supporting.add("at stronghold");
            confidence += 0.35;
        }

        // Combat indicators (max 0.35)
        int hostileMobs = gameState.getNearbyHostileMobCount();
        if (hostileMobs >= 5) {
            supporting.add("many hostiles nearby");
            confidence += 0.35;
        } else if (hostileMobs >= 3) {
            supporting.add("multiple hostiles");
            confidence += 0.25;
        } else if (hostileMobs > 0) {
            supporting.add("hostiles present");
            confidence += 0.15;
        }

        // Boss entities (max 0.12)
        if (!gameState.getNearbyBossEntities().isEmpty()) {
            supporting.add("boss entity nearby");
            confidence += 0.12;
        }

        // Player state (max 0.08)
        long timeSinceAttack = gameState.getTimeSinceLastAttack();
        if (timeSinceAttack >= 0 && timeSinceAttack < 5000) {
            supporting.add("recently attacked");
            confidence += 0.08;
        }

        // Check for conflicting evidence
        if (gameState.isSwimming()) {
            conflicting.add("swimming");
            confidence -= 0.25;
        }

        if (gameState.getNearbyPassiveMobCount() > 5 && hostileMobs == 0) {
            conflicting.add("peaceful area");
            confidence -= 0.35;
        }

        if (gameState.getMovementSpeed() < 0.01) {
            conflicting.add("stationary");
            confidence -= 0.20;
        }

        return new ActivityCandidate(ACTIVITY_RAIDING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectSleeping(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Equipment indicators (max 0.35)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null && AsciiText.lower(mainHand).contains("bed")) {
            supporting.add("holding bed");
            confidence += 0.35;
        }

        // Movement indicators (max 0.30)
        if (gameState.getMovementSpeed() < 0.001) {
            supporting.add("completely stationary");
            confidence += 0.30;
        } else if (gameState.getMovementSpeed() < 0.01) {
            supporting.add("nearly stationary");
            confidence += 0.20;
        }

        // Time and environmental indicators (max 0.22)
        long gameTime = gameState.getGameTime();
        boolean isNight = gameTime >= 12542 && gameTime <= 23459;
        if (isNight) {
            supporting.add("nighttime");
            confidence += 0.22;
        }

        // Location indicators (max 0.13)
        if (!gameState.canSeeSky() && gameState.getLightLevel() < 8) {
            supporting.add("sheltered dark area");
            confidence += 0.13;
        }

        // Check for conflicting evidence
        if (gameState.isSprinting()) {
            conflicting.add("sprinting");
            confidence -= 0.40;
        }

        if (gameState.isSwimming() || gameState.isFlying()) {
            conflicting.add("not on ground");
            confidence -= 0.35;
        }

        if (gameState.getNearbyHostileMobCount() > 0) {
            conflicting.add("hostiles nearby");
            confidence -= 0.30;
        }

        if (gameState.getMovementSpeed() > 0.05) {
            conflicting.add("moving");
            confidence -= 0.35;
        }

        return new ActivityCandidate(ACTIVITY_SLEEPING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectEating(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Food item indicators (max 0.60)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("golden_apple") || itemLower.contains("enchanted")) {
                supporting.add("holding special food");
                confidence += 0.60;
            } else if (itemLower.contains("cooked") || itemLower.contains("steak") ||
                    itemLower.contains("porkchop") || itemLower.contains("chicken")) {
                supporting.add("holding cooked food");
                confidence += 0.52;
            } else if (itemLower.contains("bread") || itemLower.contains("apple") ||
                    itemLower.contains("carrot") || itemLower.contains("potato")) {
                supporting.add("holding basic food");
                confidence += 0.45;
            } else if (itemLower.contains("fish") || itemLower.contains("cookie") ||
                    itemLower.contains("cake") || itemLower.contains("pie")) {
                supporting.add("holding food");
                confidence += 0.42;
            }
        }

        // Movement indicators (max 0.22)
        if (gameState.getMovementSpeed() < 0.001) {
            supporting.add("stationary");
            confidence += 0.22;
        } else if (gameState.getMovementSpeed() < 0.05) {
            supporting.add("minimal movement");
            confidence += 0.15;
        }

        // Health context (max 0.18)
        float health = gameState.getHealth();
        float maxHealth = gameState.getMaxHealth();
        if (health < maxHealth * 0.5) {
            supporting.add("low health");
            confidence += 0.18;
        } else if (health < maxHealth * 0.8) {
            supporting.add("damaged");
            confidence += 0.10;
        }

        // Check for conflicting evidence
        if (gameState.isSprinting()) {
            conflicting.add("sprinting");
            confidence -= 0.40;
        }

        if (gameState.isSwimming()) {
            conflicting.add("swimming");
            confidence -= 0.35;
        }

        if (gameState.getNearbyHostileMobCount() > 1) {
            conflicting.add("combat situation");
            confidence -= 0.25;
        }

        return new ActivityCandidate(ACTIVITY_EATING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectCrafting(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Equipment indicators (max 0.48)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("crafting_table")) {
                supporting.add("holding crafting table");
                confidence += 0.48;
            } else if (itemLower.contains("stick") || itemLower.contains("plank")) {
                supporting.add("holding crafting material");
                confidence += 0.25;
            }
        }

        // Movement indicators (max 0.28)
        if (gameState.getMovementSpeed() < 0.001) {
            supporting.add("stationary");
            confidence += 0.28;
        } else if (gameState.getMovementSpeed() < 0.05) {
            supporting.add("minimal movement");
            confidence += 0.18;
        }

        // Environmental context (max 0.15)
        if (!gameState.canSeeSky() && gameState.getLightLevel() >= 8) {
            supporting.add("sheltered with good light");
            confidence += 0.15;
        }

        // Location context (max 0.09)
        List<String> structures = gameState.getNearbyStructures();
        if (structures.contains("minecraft:village")) {
            supporting.add("in settlement");
            confidence += 0.09;
        }

        // Check for conflicting evidence
        if (gameState.isSprinting()) {
            conflicting.add("sprinting");
            confidence -= 0.35;
        }

        if (gameState.isSwimming() || gameState.isFlying()) {
            conflicting.add("not on ground");
            confidence -= 0.30;
        }

        if (gameState.getNearbyHostileMobCount() > 2) {
            conflicting.add("hostiles nearby");
            confidence -= 0.25;
        }

        return new ActivityCandidate(ACTIVITY_CRAFTING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectEnchanting(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Equipment indicators (max 0.55)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("enchanting_table")) {
                supporting.add("holding enchanting table");
                confidence += 0.55;
            } else if (itemLower.contains("enchanted_book")) {
                supporting.add("holding enchanted book");
                confidence += 0.45;
            } else if (itemLower.contains("book")) {
                supporting.add("holding book");
                confidence += 0.35;
            } else if (itemLower.contains("lapis")) {
                supporting.add("holding lapis lazuli");
                confidence += 0.30;
            }
        }

        // Movement indicators (max 0.25)
        if (gameState.getMovementSpeed() < 0.001) {
            supporting.add("stationary");
            confidence += 0.25;
        } else if (gameState.getMovementSpeed() < 0.05) {
            supporting.add("minimal movement");
            confidence += 0.17;
        }

        // Environmental context (max 0.12)
        if (!gameState.canSeeSky() && gameState.getLightLevel() >= 10) {
            supporting.add("well-lit interior");
            confidence += 0.12;
        }

        // Off-hand context (max 0.08)
        String offHand = gameState.getOffHandItem();
        if (offHand != null && (AsciiText.lower(offHand).contains("book") ||
                AsciiText.lower(offHand).contains("lapis"))) {
            supporting.add("enchanting materials in off-hand");
            confidence += 0.08;
        }

        // Check for conflicting evidence
        if (gameState.isSprinting()) {
            conflicting.add("sprinting");
            confidence -= 0.35;
        }

        if (gameState.isSwimming() || gameState.isFlying()) {
            conflicting.add("not on ground");
            confidence -= 0.30;
        }

        if (gameState.getNearbyHostileMobCount() > 1) {
            conflicting.add("hostiles nearby");
            confidence -= 0.25;
        }

        return new ActivityCandidate(ACTIVITY_ENCHANTING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectSmithing(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Equipment indicators (max 0.52)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("smithing_table")) {
                supporting.add("holding smithing table");
                confidence += 0.52;
            } else if (itemLower.contains("anvil")) {
                supporting.add("holding anvil");
                confidence += 0.48;
            } else if (itemLower.contains("netherite") || itemLower.contains("diamond")) {
                supporting.add("holding upgrade material");
                confidence += 0.35;
            } else if (itemLower.contains("ingot")) {
                supporting.add("holding metal ingot");
                confidence += 0.28;
            }
        }

        // Movement indicators (max 0.26)
        if (gameState.getMovementSpeed() < 0.001) {
            supporting.add("stationary");
            confidence += 0.26;
        } else if (gameState.getMovementSpeed() < 0.05) {
            supporting.add("minimal movement");
            confidence += 0.18;
        }

        // Environmental context (max 0.14)
        if (!gameState.canSeeSky() && gameState.getLightLevel() >= 8) {
            supporting.add("sheltered workspace");
            confidence += 0.14;
        }

        // Off-hand context (max 0.08)
        String offHand = gameState.getOffHandItem();
        if (offHand != null && (AsciiText.lower(offHand).contains("netherite") ||
                AsciiText.lower(offHand).contains("diamond") ||
                AsciiText.lower(offHand).contains("ingot"))) {
            supporting.add("materials in off-hand");
            confidence += 0.08;
        }

        // Check for conflicting evidence
        if (gameState.isSprinting()) {
            conflicting.add("sprinting");
            confidence -= 0.35;
        }

        if (gameState.isSwimming() || gameState.isFlying()) {
            conflicting.add("not on ground");
            confidence -= 0.30;
        }

        if (gameState.getNearbyHostileMobCount() > 2) {
            conflicting.add("hostiles nearby");
            confidence -= 0.25;
        }

        return new ActivityCandidate(ACTIVITY_SMITHING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectBrewing(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Equipment indicators (max 0.50)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("brewing_stand")) {
                supporting.add("holding brewing stand");
                confidence += 0.50;
            } else if (itemLower.contains("potion") && !itemLower.contains("splash")) {
                supporting.add("holding potion");
                confidence += 0.38;
            } else if (itemLower.contains("splash_potion")) {
                supporting.add("holding splash potion");
                confidence += 0.35;
            } else if (itemLower.contains("blaze_powder") || itemLower.contains("nether_wart")) {
                supporting.add("holding brewing ingredient");
                confidence += 0.32;
            } else if (itemLower.contains("glass_bottle")) {
                supporting.add("holding glass bottle");
                confidence += 0.25;
            }
        }

        // Movement indicators (max 0.27)
        if (gameState.getMovementSpeed() < 0.001) {
            supporting.add("stationary");
            confidence += 0.27;
        } else if (gameState.getMovementSpeed() < 0.05) {
            supporting.add("minimal movement");
            confidence += 0.18;
        }

        // Environmental context (max 0.15)
        if (!gameState.canSeeSky() && gameState.getLightLevel() >= 8) {
            supporting.add("sheltered workspace");
            confidence += 0.15;
        }

        // Off-hand context (max 0.08)
        String offHand = gameState.getOffHandItem();
        if (offHand != null && (AsciiText.lower(offHand).contains("potion") ||
                AsciiText.lower(offHand).contains("bottle") ||
                AsciiText.lower(offHand).contains("blaze"))) {
            supporting.add("brewing materials in off-hand");
            confidence += 0.08;
        }

        // Check for conflicting evidence
        if (gameState.isSprinting()) {
            conflicting.add("sprinting");
            confidence -= 0.35;
        }

        if (gameState.isSwimming() || gameState.isFlying()) {
            conflicting.add("not on ground");
            confidence -= 0.30;
        }

        if (gameState.getNearbyHostileMobCount() > 2) {
            conflicting.add("hostiles nearby");
            confidence -= 0.25;
        }

        return new ActivityCandidate(ACTIVITY_BREWING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectRiding(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Primary indicator: riding state (max 0.70)
        if (gameState.isRiding()) {
            supporting.add("riding vehicle/mount");
            confidence += 0.70;
        }

        // Movement context (max 0.18)
        double movementSpeed = gameState.getMovementSpeed();
        if (movementSpeed > 0.15) {
            supporting.add("moving very fast");
            confidence += 0.18;
        } else if (movementSpeed > 0.08) {
            supporting.add("moving at mount speed");
            confidence += 0.12;
        }

        // Equipment context (max 0.12)
        String mainHand = gameState.getMainHandItem();
        if (mainHand != null) {
            String itemLower = AsciiText.lower(mainHand);
            if (itemLower.contains("saddle") || itemLower.contains("carrot_on_a_stick") ||
                    itemLower.contains("warped_fungus_on_a_stick")) {
                supporting.add("holding mount control item");
                confidence += 0.12;
            }
        }

        // Check for conflicting evidence
        if (gameState.isSwimming()) {
            conflicting.add("swimming");
            confidence -= 0.40;
        }

        if (gameState.isFlying()) {
            conflicting.add("flying (not riding)");
            confidence -= 0.45;
        }

        if (movementSpeed < 0.001) {
            conflicting.add("not moving");
            confidence -= 0.25;
        }

        return new ActivityCandidate(ACTIVITY_RIDING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectGliding(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Primary indicator: wearing elytra (max 0.50)
        List<String> armor = gameState.getArmorItems();
        boolean hasElytra = armor.stream()
                .anyMatch(item -> item != null && AsciiText.lower(item).contains("elytra"));
        if (hasElytra) {
            supporting.add("wearing elytra");
            confidence += 0.50;
        }

        // Altitude indicators (max 0.25)
        int yLevel = gameState.getYLevel();
        int seaLevel = gameState.getSeaLevel();
        if (yLevel > seaLevel + 100) {
            supporting.add("very high altitude");
            confidence += 0.25;
        } else if (yLevel > seaLevel + 50) {
            supporting.add("high altitude");
            confidence += 0.18;
        } else if (yLevel > seaLevel + 25) {
            supporting.add("elevated");
            confidence += 0.12;
        }

        // Movement indicators (max 0.18)
        double movementSpeed = gameState.getMovementSpeed();
        if (movementSpeed > 0.20) {
            supporting.add("moving very fast");
            confidence += 0.18;
        } else if (movementSpeed > 0.12) {
            supporting.add("gliding speed");
            confidence += 0.12;
        }

        // Sky visibility (max 0.07)
        if (gameState.canSeeSky()) {
            supporting.add("in open air");
            confidence += 0.07;
        }

        // Check for conflicting evidence
        if (gameState.isSwimming()) {
            conflicting.add("swimming");
            confidence -= 0.45;
        }

        if (gameState.isFlying() && !hasElytra) {
            conflicting.add("creative flying");
            confidence -= 0.50;
        }

        if (yLevel < seaLevel) {
            conflicting.add("below sea level");
            confidence -= 0.35;
        }

        if (movementSpeed < 0.03) {
            conflicting.add("moving too slowly");
            confidence -= 0.30;
        }

        if (!gameState.canSeeSky() && yLevel < seaLevel + 10) {
            conflicting.add("underground/enclosed");
            confidence -= 0.40;
        }

        return new ActivityCandidate(ACTIVITY_GLIDING, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    private ActivityCandidate detectIdle(IGameState gameState) {
        List<String> supporting = new ArrayList<>();
        List<String> conflicting = new ArrayList<>();
        double confidence = 0.0;

        // Movement indicators (max 0.35)
        double movementSpeed = gameState.getMovementSpeed();
        if (movementSpeed < 0.001) {
            supporting.add("completely stationary");
            confidence += 0.35;
        } else if (movementSpeed < 0.01) {
            supporting.add("barely moving");
            confidence += 0.25;
        } else if (movementSpeed < 0.03) {
            supporting.add("minimal movement");
            confidence += 0.15;
        }

        // Equipment indicators (max 0.22)
        String mainHand = gameState.getMainHandItem();
        if (mainHand == null || mainHand.isEmpty() || mainHand.equals("minecraft:air")) {
            supporting.add("empty hands");
            confidence += 0.22;
        }

        // Player state indicators (max 0.25)
        if (!gameState.isSprinting() && !gameState.isSneaking() &&
                !gameState.isSwimming() && !gameState.isFlying() &&
                !gameState.isRiding()) {
            supporting.add("no active movement states");
            confidence += 0.25;
        }

        // Environmental context (max 0.18)
        if (gameState.getNearbyHostileMobCount() == 0 &&
                gameState.getNearbyPassiveMobCount() <= 3) {
            supporting.add("peaceful quiet area");
            confidence += 0.12;
        }

        if (gameState.getLightLevel() >= 8) {
            supporting.add("safe light level");
            confidence += 0.06;
        }

        // Check for conflicting evidence
        if (movementSpeed > 0.05) {
            conflicting.add("moving");
            confidence -= 0.40;
        }

        if (gameState.isSprinting()) {
            conflicting.add("sprinting");
            confidence -= 0.50;
        }

        if (gameState.isSwimming() || gameState.isFlying() || gameState.isRiding()) {
            conflicting.add("active movement state");
            confidence -= 0.45;
        }

        if (gameState.getNearbyHostileMobCount() > 2) {
            conflicting.add("hostiles nearby");
            confidence -= 0.30;
        }

        long timeSinceAttack = gameState.getTimeSinceLastAttack();
        if (timeSinceAttack >= 0 && timeSinceAttack < 3000) {
            conflicting.add("recently in combat");
            confidence -= 0.25;
        }

        return new ActivityCandidate(ACTIVITY_IDLE, confidence,
                supporting.toArray(new String[0]),
                conflicting.toArray(new String[0]));
    }

    // Helper class for activity candidates
    private static class ActivityCandidate {
        final String activity;
        final double confidence;
        final String[] supportingEvidence;
        final String[] conflictingEvidence;

        ActivityCandidate(String activity, double confidence,
                String[] supportingEvidence, String[] conflictingEvidence) {
            this.activity = activity;
            this.confidence = Math.max(0.0, Math.min(1.0, confidence));
            this.supportingEvidence = supportingEvidence;
            this.conflictingEvidence = conflictingEvidence;
        }
    }
}
