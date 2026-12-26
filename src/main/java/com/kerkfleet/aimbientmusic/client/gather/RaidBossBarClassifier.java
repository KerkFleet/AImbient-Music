package com.kerkfleet.aimbientmusic.client.gather;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Classifies a visible boss bar as a raid or another boss.
 *
 * Name is checked first, then color. Unknown names and colors are not a raid.
 * Lane stays {@code BOSS} either way.
 */
public final class RaidBossBarClassifier {

    /** Vanilla raid bar color. */
    public static final String RAID_COLOR = "red";

    /** Vanilla Ender Dragon bar color. */
    public static final String DRAGON_COLOR = "pink";

    /** Vanilla Wither bar color. */
    public static final String WITHER_COLOR = "purple";

    private RaidBossBarClassifier() {
    }

    /**
     * True when the bar name or color identifies a pillager raid.
     *
     * @param name  visible bar name or translation key
     * @param color bar color name
     * @return true for a raid bar
     */
    public static boolean raidActive(String name, String color) {
        NameKind named = classifyName(name);
        if (named == NameKind.RAID) {
            return true;
        }
        if (named == NameKind.BOSS) {
            return false;
        }
        if (name != null && !name.isBlank()) {
            return false;
        }
        return classifyColor(color);
    }

    /**
     * Name-first classification.
     *
     * @param name visible bar name or translation key
     * @return raid, known boss, or unknown
     */
    static NameKind classifyName(String name) {
        if (name == null || name.isBlank()) {
            return NameKind.UNKNOWN;
        }
        String folded = AsciiText.lower(name.trim());
        if (folded.contains("raid") || folded.contains("event.minecraft.raid")) {
            return NameKind.RAID;
        }
        if (folded.contains("ender dragon")
                || folded.contains("ender_dragon")
                || folded.contains("wither")
                || folded.contains("entity.minecraft.ender_dragon")
                || folded.contains("entity.minecraft.wither")) {
            return NameKind.BOSS;
        }
        return NameKind.UNKNOWN;
    }

    enum NameKind {
        RAID,
        BOSS,
        UNKNOWN
    }

    /**
     * Color fallback. Raid is red. Dragon pink and wither purple are not raids.
     * Unknown colors are not raids.
     *
     * @param color bar color name
     * @return true only for the raid color
     */
    static boolean classifyColor(String color) {
        if (color == null || color.isBlank()) {
            return false;
        }
        String folded = AsciiText.lower(color.trim());
        if (DRAGON_COLOR.equals(folded) || WITHER_COLOR.equals(folded)) {
            return false;
        }
        return RAID_COLOR.equals(folded);
    }
}
