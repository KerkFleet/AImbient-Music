package com.kerkfleet.aimbientmusic.client.audio;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Spec 2 DW-7: cancel {@code minecraft:music.*} on MUSIC only while AImbient
 * owns music. Pure policy on sound id, source, and ownership.
 */
class VanillaMusicSuppressionTest {

    @Test
    @DisplayName("Vanilla minecraft:music.* on MUSIC is cancelled only while AImbient owns music")
    void vanillaMusicCancelledOnlyWhileOwned() {
        assertTrue(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:music.game", "MUSIC", true));
        assertTrue(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:music.menu", "music", true));
        assertTrue(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:music.nether.nether_wastes", "MUSIC", true));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:music.game", "MUSIC", false));
    }

    @Test
    @DisplayName("Music discs, note blocks, other sources, and other mods' music pass")
    void discsNoteBlocksOtherSourcesAndOtherModsPass() {
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:music_disc.cat", "MUSIC", true));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:music_disc.cat", "RECORDS", true));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:music.game", "RECORDS", true));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:block.note_block.harp", "RECORDS", true));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel("minecraft:block.note_block.harp", "BLOCKS", true));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel("musicmod:theme", "MUSIC", true));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel("dynamicmusic:combat", "MUSIC", true));
        assertTrue(VanillaMusicSuppressionPolicy.isVanillaMusic("minecraft:music.game"));
        assertFalse(VanillaMusicSuppressionPolicy.isVanillaMusic("minecraft:music_disc.cat"));
    }

    @Test
    @DisplayName("Hand-back when disabled, muted, or opted out drops ownership")
    void handBackWhenDisabledMutedOrOptedOut() {
        assertTrue(VanillaMusicSuppressionPolicy.ownsMusic(true, false, false));
        assertFalse(VanillaMusicSuppressionPolicy.ownsMusic(false, false, false));
        assertFalse(VanillaMusicSuppressionPolicy.ownsMusic(true, true, false));
        assertFalse(VanillaMusicSuppressionPolicy.ownsMusic(true, false, true));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel(
                "minecraft:music.game", "MUSIC",
                VanillaMusicSuppressionPolicy.ownsMusic(false, false, false)));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel(
                "minecraft:music.game", "MUSIC",
                VanillaMusicSuppressionPolicy.ownsMusic(true, true, false)));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel(
                "minecraft:music.game", "MUSIC",
                VanillaMusicSuppressionPolicy.ownsMusic(true, false, true)));
    }
}
