package com.kerkfleet.aimbientmusic.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.processing.context.GameContext;

/**
 * Tests for saved-track context metadata.
 *
 * @author KerkFleet
 */
class StoredAudioTrackTest {

    @Test
    @DisplayName("Should keep source context, path, format, and duration")
    void shouldKeepSourceContext() {
        IGameContext source = GameContext.builder()
                .withBiomeCategory(BiomeCategory.DESERT)
                .withWeather("clear")
                .withTimeOfDay("dusk")
                .withDimension("overworld")
                .withUnderground(false)
                .withCurrentActivity("building")
                .withHeightBand("surface")
                .withNearbyStructure("village")
                .withInCombat(true)
                .withNearBoss(true)
                .withHealthLevel("critical")
                .build();

        StoredAudioTrack track = StoredAudioTrack.builder("desert-1", "tracks/desert-1.ogg")
                .withSourceContext(source)
                .withFormat("wav")
                .withDurationMillis(12_000L)
                .withName("Desert dusk")
                .withMoodTags(Set.of("tense"))
                .build();

        assertEquals("desert-1", track.getId());
        assertEquals("Desert dusk", track.getName());
        assertEquals("tracks/desert-1.ogg", track.getAudioPath());
        assertEquals("wav", track.getFormat());
        assertEquals(12_000L, track.getDurationMillis());
        assertEquals(BiomeCategory.DESERT, track.getBiomeCategory());
        assertEquals("clear", track.getWeather());
        assertEquals("dusk", track.getTimeOfDay());
        assertEquals("overworld", track.getDimension());
        assertFalse(track.isUnderground());
        assertEquals("building", track.getCurrentActivity());
        assertEquals("surface", track.getHeightBand());
        assertEquals("village", track.getNearbyStructure());
        assertTrue(track.isInCombat());
        assertTrue(track.isNearBoss());
        assertEquals("critical", track.getHealthLevel());
        assertEquals(Set.of(BiomeCategory.DESERT), track.getCompatibleBiomes());
        assertEquals(Set.of("tense"), track.getMoodTags());
        assertTrue(track.isGenerated());
        assertTrue(track.isAvailable());
    }

    @Test
    @DisplayName("Should score default similarity weights against the current context")
    void shouldCalculateDefaultCompatibility() {
        IGameContext current = GameContext.builder()
                .withBiomeCategory(BiomeCategory.FOREST)
                .withWeather("rain")
                .withTimeOfDay("night")
                .withDimension("overworld")
                .withCurrentActivity("exploring")
                .withInCombat(false)
                .build();
        StoredAudioTrack same = StoredAudioTrack.builder("same", "tracks/same.ogg")
                .withSourceContext(current)
                .build();
        StoredAudioTrack biomeOnly = StoredAudioTrack.builder("biome", "tracks/biome.ogg")
                .withBiomeCategory(BiomeCategory.FOREST)
                .withWeather("clear")
                .withTimeOfDay("day")
                .withDimension("nether")
                .withCurrentActivity("mining")
                .withInCombat(true)
                .build();

        assertEquals(1.0, same.calculateCompatibility(current), 1.0e-9);
        assertEquals(0.3, biomeOnly.calculateCompatibility(current), 1.0e-9);
        assertEquals(0.0, same.calculateCompatibility(null), 0.0);
    }

    @Test
    @DisplayName("Should reject a blank id, path, or format")
    void shouldRejectBlankIdentity() {
        assertThrows(NullPointerException.class, () -> StoredAudioTrack.builder(null, "tracks/a.ogg"));
        assertThrows(IllegalArgumentException.class, () -> StoredAudioTrack.builder("  ", "tracks/a.ogg"));
        assertThrows(IllegalArgumentException.class, () -> StoredAudioTrack.builder("a", " "));
        assertThrows(IllegalArgumentException.class,
                () -> StoredAudioTrack.builder("a", "tracks/a.ogg").withFormat(" ").build());
    }
}
