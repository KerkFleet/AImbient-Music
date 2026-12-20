package com.kerkfleet.aimbientmusic.strategy.context;

import java.util.List;
import java.util.Objects;

/**
 * Result of combat detection containing combat status and details.
 * 
 * This immutable class encapsulates the result of interpreting game state
 * for combat situations, including which combat rules were triggered and
 * additional context for music generation decisions.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class CombatDetectionResult {

    private final boolean inCombat;
    private final boolean isBossCombat;
    private final CombatType combatType;
    private final String triggeredRule;
    private final int mobCount;
    private final int mobsTargeting;
    private final List<String> nearbyBosses;
    private final boolean hasWeapon;
    private final boolean hasRecentDamage;
    private final int damageExchangeCount;
    private final String contextDescription;
    private final long detectionTimestamp;

    /**
     * Creates a new combat detection result.
     * 
     * @param inCombat            true if player is in combat
     * @param isBossCombat        true if this is boss combat
     * @param combatType          the type of combat detected
     * @param triggeredRule       which combat rule was triggered (e.g., "Rule1",
     *                            "Boss")
     * @param mobCount            total nearby hostile mob count
     * @param mobsTargeting       number of mobs targeting the player
     * @param nearbyBosses        list of nearby boss entity types
     * @param hasWeapon           true if player has weapon equipped
     * @param hasRecentDamage     true if player has taken recent damage
     * @param damageExchangeCount number of recent damage exchanges
     * @param contextDescription  musical context description for AI generation
     * @param detectionTimestamp  when this detection was performed
     */
    public CombatDetectionResult(boolean inCombat, boolean isBossCombat, CombatType combatType,
            String triggeredRule, int mobCount, int mobsTargeting,
            List<String> nearbyBosses, boolean hasWeapon, boolean hasRecentDamage,
            int damageExchangeCount, String contextDescription, long detectionTimestamp) {
        this.inCombat = inCombat;
        this.isBossCombat = isBossCombat;
        this.combatType = combatType != null ? combatType : CombatType.NONE;
        this.triggeredRule = triggeredRule;
        this.mobCount = mobCount;
        this.mobsTargeting = mobsTargeting;
        this.nearbyBosses = nearbyBosses != null ? List.copyOf(nearbyBosses) : List.of();
        this.hasWeapon = hasWeapon;
        this.hasRecentDamage = hasRecentDamage;
        this.damageExchangeCount = damageExchangeCount;
        this.contextDescription = contextDescription != null ? contextDescription : "";
        this.detectionTimestamp = detectionTimestamp;
    }

    /**
     * Creates a no-combat result.
     * 
     * @param mobCount           total nearby hostile mob count
     * @param mobsTargeting      number of mobs targeting the player
     * @param hasWeapon          true if player has weapon equipped
     * @param detectionTimestamp when this detection was performed
     * @return combat detection result indicating no combat
     */
    public static CombatDetectionResult noCombat(int mobCount, int mobsTargeting, boolean hasWeapon,
            long detectionTimestamp) {
        return new CombatDetectionResult(false, false, CombatType.NONE, null, mobCount, mobsTargeting,
                List.of(), hasWeapon, false, 0, "No combat detected", detectionTimestamp);
    }

    /**
     * Creates a boss combat result.
     * 
     * @param nearbyBosses       list of nearby boss entity types
     * @param contextDescription musical context description
     * @param detectionTimestamp when this detection was performed
     * @return combat detection result indicating boss combat
     */
    public static CombatDetectionResult bossCombat(List<String> nearbyBosses, String contextDescription,
            long detectionTimestamp) {
        return new CombatDetectionResult(true, true, CombatType.BOSS, "Boss", 0, 0,
                nearbyBosses, false, false, 0, contextDescription, detectionTimestamp);
    }

    /**
     * Checks if the player is in combat.
     * 
     * @return true if in combat
     */
    public boolean isInCombat() {
        return inCombat;
    }

    /**
     * Checks if this is boss combat.
     * 
     * @return true if boss combat
     */
    public boolean isBossCombat() {
        return isBossCombat;
    }

    /**
     * Gets the type of combat detected.
     * 
     * @return combat type
     */
    public CombatType getCombatType() {
        return combatType;
    }

    /**
     * Gets the combat rule that was triggered.
     * 
     * @return triggered rule name (e.g., "Rule1", "Rule2", "Rule3", "Boss")
     */
    public String getTriggeredRule() {
        return triggeredRule;
    }

    /**
     * Gets the total nearby hostile mob count.
     * 
     * @return nearby hostile mob count
     */
    public int getMobCount() {
        return mobCount;
    }

    /**
     * Gets the number of mobs targeting the player.
     * 
     * @return mobs targeting player count
     */
    public int getMobsTargeting() {
        return mobsTargeting;
    }

    /**
     * Gets the list of nearby boss entity types.
     * 
     * @return unmodifiable list of boss entity types
     */
    public List<String> getNearbyBosses() {
        return nearbyBosses;
    }

    /**
     * Checks if the player has a weapon equipped.
     * 
     * @return true if weapon equipped
     */
    public boolean hasWeapon() {
        return hasWeapon;
    }

    /**
     * Checks if the player has taken recent damage.
     * 
     * @return true if recent damage taken
     */
    public boolean hasRecentDamage() {
        return hasRecentDamage;
    }

    /**
     * Gets the number of recent damage exchanges.
     * 
     * @return damage exchange count
     */
    public int getDamageExchangeCount() {
        return damageExchangeCount;
    }

    /**
     * Gets the musical context description.
     * 
     * @return context description for AI music generation
     */
    public String getContextDescription() {
        return contextDescription;
    }

    /**
     * Gets the timestamp when this detection was performed.
     * 
     * @return detection timestamp in milliseconds
     */
    public long getDetectionTimestamp() {
        return detectionTimestamp;
    }

    /**
     * Gets the combat intensity level (0.0 to 1.0).
     * 
     * Higher values indicate more intense combat situations.
     * 
     * @return combat intensity level
     */
    public float getCombatIntensity() {
        if (!inCombat) {
            return 0.0f;
        }
        if (isBossCombat) {
            return 1.0f;
        }

        // Calculate intensity based on mob count and combat factors
        float intensity = Math.min(mobsTargeting / 10.0f, 1.0f); // Scale mob count
        if (hasWeapon) {
            intensity += 0.1f;
        }
        if (hasRecentDamage) {
            intensity += 0.2f;
        }
        if (damageExchangeCount > 2) {
            intensity += 0.2f;
        }

        return Math.min(intensity, 1.0f);
    }

    /**
     * Gets a summary string for logging and debugging.
     * 
     * @return summary string
     */
    public String getSummary() {
        if (!inCombat) {
            return String.format("No combat (mobs: %d, targeting: %d)", mobCount, mobsTargeting);
        }

        if (isBossCombat) {
            return String.format("Boss combat detected (bosses: %s)", String.join(", ", nearbyBosses));
        }

        return String.format("Combat via %s (targeting: %d, weapon: %s, damage: %s, exchanges: %d)",
                triggeredRule, mobsTargeting, hasWeapon, hasRecentDamage, damageExchangeCount);
    }

    /**
     * Enumeration of combat types.
     */
    public enum CombatType {
        /** No combat detected */
        NONE,
        /** Normal mob combat (Rules 1-3) */
        NORMAL,
        /** Boss combat */
        BOSS,
        /** Elite/mini-boss combat */
        ELITE
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        CombatDetectionResult that = (CombatDetectionResult) o;
        return inCombat == that.inCombat &&
                isBossCombat == that.isBossCombat &&
                mobCount == that.mobCount &&
                mobsTargeting == that.mobsTargeting &&
                hasWeapon == that.hasWeapon &&
                hasRecentDamage == that.hasRecentDamage &&
                damageExchangeCount == that.damageExchangeCount &&
                detectionTimestamp == that.detectionTimestamp &&
                combatType == that.combatType &&
                Objects.equals(triggeredRule, that.triggeredRule) &&
                Objects.equals(nearbyBosses, that.nearbyBosses) &&
                Objects.equals(contextDescription, that.contextDescription);
    }

    @Override
    public int hashCode() {
        return Objects.hash(inCombat, isBossCombat, combatType, triggeredRule, mobCount,
                mobsTargeting, nearbyBosses, hasWeapon, hasRecentDamage,
                damageExchangeCount, contextDescription, detectionTimestamp);
    }

    @Override
    public String toString() {
        return "CombatDetectionResult{" +
                "inCombat=" + inCombat +
                ", type=" + combatType +
                ", rule='" + triggeredRule + '\'' +
                ", mobsTargeting=" + mobsTargeting +
                ", intensity=" + String.format("%.2f", getCombatIntensity()) +
                '}';
    }
}
