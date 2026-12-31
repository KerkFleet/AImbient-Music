package com.kerkfleet.aimbientmusic.client.gather;

import java.util.Map;
import java.util.Set;

/**
 * Built-in vanilla aggro signals keyed by entity type. Holds replace the
 * generic 2.0 s flag hold for those rows.
 */
public final class VanillaAggroTable {

    /** Signal kinds used by the vanilla table and generic flag path. */
    public enum Signal {
        FLAG,
        CREEPER_SWELL,
        ENDERMAN_ANGER,
        GHAST_CHARGE,
        BLAZE_CHARGE,
        GUARDIAN_BEAM,
        SHULKER_PEEK,
        VEX_CHARGE,
        DAMAGE_TRADED,
        PILLAGER
    }

    private static final Map<String, Signal> SIGNALS = Map.ofEntries(
            Map.entry("minecraft:creeper", Signal.CREEPER_SWELL),
            Map.entry("minecraft:enderman", Signal.ENDERMAN_ANGER),
            Map.entry("minecraft:ghast", Signal.GHAST_CHARGE),
            Map.entry("minecraft:blaze", Signal.BLAZE_CHARGE),
            Map.entry("minecraft:guardian", Signal.GUARDIAN_BEAM),
            Map.entry("minecraft:elder_guardian", Signal.GUARDIAN_BEAM),
            Map.entry("minecraft:shulker", Signal.SHULKER_PEEK),
            Map.entry("minecraft:vex", Signal.VEX_CHARGE),
            Map.entry("minecraft:phantom", Signal.DAMAGE_TRADED),
            Map.entry("minecraft:slime", Signal.DAMAGE_TRADED),
            Map.entry("minecraft:magma_cube", Signal.DAMAGE_TRADED),
            Map.entry("minecraft:witch", Signal.DAMAGE_TRADED),
            Map.entry("minecraft:evoker", Signal.DAMAGE_TRADED),
            Map.entry("minecraft:pillager", Signal.PILLAGER));

    private static final Set<String> ZOMBIE_FAMILY = Set.of(
            "minecraft:zombie",
            "minecraft:husk",
            "minecraft:zombie_villager",
            "minecraft:zombified_piglin",
            "minecraft:drowned");

    private VanillaAggroTable() {
    }

    /**
     * Signal kind for an entity type. Unknown types use the generic flag.
     *
     * @param entityTypeId registry id
     * @return signal kind
     */
    public static Signal signalFor(String entityTypeId) {
        if (entityTypeId == null) {
            return Signal.FLAG;
        }
        return SIGNALS.getOrDefault(entityTypeId, Signal.FLAG);
    }

    /**
     * Hold after a vanilla-table signal was last seen, or {@code 0} when the
     * signal has no extra hold.
     *
     * @param signal signal kind
     * @return hold in milliseconds
     */
    public static long holdMillis(Signal signal) {
        if (signal == Signal.GHAST_CHARGE
                || signal == Signal.GUARDIAN_BEAM
                || signal == Signal.VEX_CHARGE) {
            return 3_000L;
        }
        if (signal == Signal.BLAZE_CHARGE) {
            return 6_000L;
        }
        return 0L;
    }

    /**
     * Damage-traded window for a type. Phantoms use 12 s.
     *
     * @param entityTypeId registry id
     * @return window in milliseconds
     */
    public static long damageWindowMillis(String entityTypeId) {
        if ("minecraft:phantom".equals(entityTypeId)) {
            return 12_000L;
        }
        return 5_000L;
    }

    /**
     * True for zombie-family types whose aggressive flag flickers in a chase.
     *
     * @param entityTypeId registry id
     * @return true for the flicker family
     */
    public static boolean zombieFamily(String entityTypeId) {
        return entityTypeId != null && ZOMBIE_FAMILY.contains(entityTypeId);
    }

    /**
     * True when the type is a vanilla id.
     *
     * @param entityTypeId registry id
     * @return true for {@code minecraft:} ids
     */
    public static boolean vanilla(String entityTypeId) {
        return entityTypeId != null && entityTypeId.startsWith("minecraft:");
    }
}
