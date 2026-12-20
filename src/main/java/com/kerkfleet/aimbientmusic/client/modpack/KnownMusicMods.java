package com.kerkfleet.aimbientmusic.client.modpack;

import java.util.List;

import com.kerkfleet.aimbientmusic.AImbientMusic;

/**
 * Music mods that already own {@code SoundSource.MUSIC}.
 * Ids stay in code so this slice does not add yaml keys.
 */
public final class KnownMusicMods {

    public static final String MUSIC_TRIGGERS = "musictriggers";
    public static final String MUSIC_HUD = "musichud";
    public static final String DYNAMIC_MUSIC = "dynamicmusic";
    public static final String AMBIENT_MUSIC = "ambientmusic";
    public static final String MUSIC_PLAYER = "musicplayer";

    public static final List<String> IDS = List.of(
            MUSIC_TRIGGERS,
            MUSIC_HUD,
            DYNAMIC_MUSIC,
            AMBIENT_MUSIC,
            MUSIC_PLAYER);

    private KnownMusicMods() {
    }

    /**
     * @param probe mod-list lookup; failures are treated as "not loaded"
     * @return true when any known music mod is loaded
     */
    public static boolean anyLoaded(ModLoadedProbe probe) {
        if (probe == null) {
            return false;
        }
        for (String modId : IDS) {
            try {
                if (probe.isLoaded(modId)) {
                    AImbientMusic.LOGGER.debug("Known music mod loaded: {}", modId);
                    return true;
                }
            } catch (Throwable failure) {
                AImbientMusic.LOGGER.debug("Mod presence check failed for {}: {}", modId, failure.toString());
            }
        }
        return false;
    }
}
