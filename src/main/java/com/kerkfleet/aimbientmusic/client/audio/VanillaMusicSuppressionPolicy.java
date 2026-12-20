package com.kerkfleet.aimbientmusic.client.audio;

/**
 * Pure vanilla-music suppression rules. No Minecraft types, so unit tests can
 * cover sound id, source, and ownership without a client.
 *
 * Cancel only {@code minecraft:music.*} on the MUSIC source while AImbient owns
 * music. Discs ({@code minecraft:music_disc.*}), note blocks, other sources, and
 * other mods' ids pass. Hand-back is ownership {@code false}.
 */
public final class VanillaMusicSuppressionPolicy {

    static final String VANILLA_NAMESPACE = "minecraft";
    static final String VANILLA_MUSIC_PATH_PREFIX = "music.";
    static final String MUSIC_DISC_PATH_PREFIX = "music_disc.";
    static final String MUSIC_SOURCE = "MUSIC";

    private VanillaMusicSuppressionPolicy() {
    }

    /**
     * AImbient owns vanilla-music suppression only while enabled, not muted, and
     * the player has not opted out.
     *
     * @param enabled   AImbient session is active and the system is ready
     * @param muted     Minecraft Music slider is 0
     * @param optedOut  player opted out through the yield preference or channel policy
     * @return true when vanilla {@code minecraft:music.*} should be cancelled
     */
    public static boolean ownsMusic(boolean enabled, boolean muted, boolean optedOut) {
        return enabled && !muted && !optedOut;
    }

    /**
     * @param soundId    sound id, {@code namespace:path} or a bare path
     * @param source     sound source name, such as {@code MUSIC}
     * @param ownsMusic  whether AImbient currently owns music
     * @return true when this play should be cancelled
     */
    public static boolean shouldCancel(String soundId, String source, boolean ownsMusic) {
        if (!ownsMusic) {
            return false;
        }
        if (!isMusicSource(source)) {
            return false;
        }
        return isVanillaMusic(soundId);
    }

    static boolean isMusicSource(String source) {
        if (source == null) {
            return false;
        }
        String trimmed = source.trim();
        return MUSIC_SOURCE.equals(trimmed) || "music".equals(trimmed);
    }

    /**
     * Vanilla background music ids are {@code minecraft:music.*}. Disc ids
     * {@code minecraft:music_disc.*} are excluded.
     *
     * @param soundId sound id
     * @return true for vanilla background music
     */
    public static boolean isVanillaMusic(String soundId) {
        if (soundId == null || soundId.isBlank()) {
            return false;
        }
        String trimmed = soundId.trim();
        String namespace = VANILLA_NAMESPACE;
        String path = trimmed;
        int colon = trimmed.indexOf(':');
        if (colon >= 0) {
            namespace = trimmed.substring(0, colon);
            path = trimmed.substring(colon + 1);
        }
        if (!VANILLA_NAMESPACE.equals(namespace)) {
            return false;
        }
        if (path.startsWith(MUSIC_DISC_PATH_PREFIX)) {
            return false;
        }
        return path.startsWith(VANILLA_MUSIC_PATH_PREFIX);
    }
}
