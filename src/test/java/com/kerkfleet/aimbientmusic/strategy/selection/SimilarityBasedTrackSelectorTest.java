package com.kerkfleet.aimbientmusic.strategy.selection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.exceptions.ConfigurationException;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.StoredAudioTrack;
import com.kerkfleet.aimbientmusic.processing.context.GameContext;

/**
 * Tests for weighted saved-track selection.
 *
 * @author KerkFleet
 */
class SimilarityBasedTrackSelectorTest {

    @Mock
    private IConfigurationManager configManager;

    @Mock
    private IAudioTrack legacyTrack;

    private SimilarityBasedTrackSelector selector;
    private IGameContext context;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.MIN_SIMILARITY)).thenReturn(0.7);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_BIOME)).thenReturn(0.3);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_WEATHER)).thenReturn(0.15);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_TIME)).thenReturn(0.15);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_ACTIVITY)).thenReturn(0.2);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_COMBAT)).thenReturn(0.1);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_DIMENSION)).thenReturn(0.1);
        selector = new SimilarityBasedTrackSelector(configManager);
        context = forestNight();
    }

    @Test
    @DisplayName("Should reject a null configuration manager or context")
    void shouldRejectNullInputs() {
        assertThrows(NullPointerException.class, () -> new SimilarityBasedTrackSelector(null));
        assertThrows(NullPointerException.class, () -> selector.select(null, List.of(), false));
    }

    @Test
    @DisplayName("Should mark generate when a new track is preferred and skip the library")
    void shouldPreferNewWithoutSearching() {
        StoredAudioTrack perfect = stored("perfect", context, 1);

        TrackSelectionResult result = selector.select(context, List.of(perfect), true);

        assertTrue(result.shouldGenerate());
        assertTrue(result.getTrack().isEmpty());
        assertEquals(0.0, result.getSimilarity(), 0.0);
    }

    @Test
    @DisplayName("Should reuse a saved track at or above minimum similarity")
    void shouldReuseSimilarTrack() {
        StoredAudioTrack close = StoredAudioTrack.builder("close", "tracks/close.ogg")
                .withSourceContext(context)
                .withInCombat(true)
                .withDimension("nether")
                .build();

        TrackSelectionResult result = selector.select(context, List.of(close), false);

        assertTrue(result.isReuse());
        assertEquals(close, result.getTrack().orElseThrow());
        assertEquals(0.8, result.getSimilarity(), 1.0e-9);
    }

    @Test
    @DisplayName("Should fall through to generate when the best score is below the minimum")
    void shouldFallThroughBelowMinimum() {
        StoredAudioTrack biomeOnly = StoredAudioTrack.builder("biome", "tracks/biome.ogg")
                .withBiomeCategory(BiomeCategory.FOREST)
                .withWeather("clear")
                .withTimeOfDay("day")
                .withCurrentActivity("mining")
                .withInCombat(true)
                .withDimension("nether")
                .build();

        TrackSelectionResult result = selector.select(context, List.of(biomeOnly), false);

        assertTrue(result.shouldGenerate());
        assertTrue(result.getTrack().isEmpty());
        assertEquals(0.3, result.getSimilarity(), 1.0e-9);
    }

    @Test
    @DisplayName("Should generate when the library is null, empty, or unavailable")
    void shouldGenerateForEmptyLibrary() {
        StoredAudioTrack hidden = StoredAudioTrack.builder("hidden", "tracks/hidden.ogg")
                .withSourceContext(context)
                .withAvailable(false)
                .build();

        assertTrue(selector.select(context, null, false).shouldGenerate());
        assertTrue(selector.select(context, Collections.emptyList(), false).shouldGenerate());
        assertTrue(selector.select(context, Arrays.asList(null, hidden), false).shouldGenerate());
    }

    @Test
    @DisplayName("Should prefer the higher score, then extra context matches, then priority")
    void shouldBreakTiesWithExtraFieldsThenPriority() {
        StoredAudioTrack weaker = StoredAudioTrack.builder("weaker", "tracks/weaker.ogg")
                .withSourceContext(context)
                .withHealthLevel("low")
                .withPriority(50)
                .build();
        StoredAudioTrack lowPriority = StoredAudioTrack.builder("low", "tracks/low.ogg")
                .withSourceContext(context)
                .withPriority(1)
                .build();
        StoredAudioTrack highPriority = StoredAudioTrack.builder("high", "tracks/high.ogg")
                .withSourceContext(context)
                .withPriority(5)
                .build();

        TrackSelectionResult result = selector.select(
                context, List.of(weaker, lowPriority, highPriority), false);

        assertEquals("high", result.getTrack().orElseThrow().getId());
    }

    @Test
    @DisplayName("Should use calculateCompatibility for tracks that are not stored context tracks")
    void shouldScoreLegacyTracksByCompatibility() {
        when(legacyTrack.isAvailable()).thenReturn(true);
        when(legacyTrack.getId()).thenReturn("legacy");
        when(legacyTrack.getPriority()).thenReturn(0);
        when(legacyTrack.calculateCompatibility(context)).thenReturn(0.9);

        TrackSelectionResult result = selector.select(context, List.of(legacyTrack), false);

        assertTrue(result.isReuse());
        assertEquals(legacyTrack, result.getTrack().orElseThrow());
        assertEquals(0.9, result.getSimilarity(), 0.0);
    }

    @Test
    @DisplayName("Should honor a configured minimum and weight")
    void shouldHonorConfiguredWeights() {
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.MIN_SIMILARITY)).thenReturn(0.95);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_BIOME)).thenReturn(0.5);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_WEATHER)).thenReturn(0.5);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_TIME)).thenReturn(0.0);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_ACTIVITY)).thenReturn(0.0);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_COMBAT)).thenReturn(0.0);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_DIMENSION)).thenReturn(0.0);
        StoredAudioTrack biomeOnly = StoredAudioTrack.builder("biome", "tracks/biome.ogg")
                .withBiomeCategory(BiomeCategory.FOREST)
                .withWeather("clear")
                .build();

        TrackSelectionResult highBar = selector.select(context, List.of(biomeOnly), false);
        assertTrue(highBar.shouldGenerate());
        assertEquals(0.5, highBar.getSimilarity(), 1.0e-9);

        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.MIN_SIMILARITY)).thenReturn(0.5);
        TrackSelectionResult weighted = selector.select(context, List.of(biomeOnly), false);
        assertTrue(weighted.isReuse());
        assertEquals(0.5, weighted.getSimilarity(), 1.0e-9);
    }

    @Test
    @DisplayName("Should use weight defaults when configuration access fails")
    void shouldUseDefaultWeightsWhenConfigFails() {
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.WEIGHT_BIOME))
                .thenThrow(new ConfigurationException("missing"));
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.MIN_SIMILARITY)).thenReturn(null);
        StoredAudioTrack close = StoredAudioTrack.builder("close", "tracks/close.ogg")
                .withSourceContext(context)
                .withInCombat(true)
                .withDimension("nether")
                .build();

        TrackSelectionResult result = selector.select(context, List.of(close), false);

        assertTrue(result.isReuse());
        assertEquals(0.8, result.getSimilarity(), 1.0e-9);
    }

    @Test
    @DisplayName("Should report the similarity strategy name")
    void shouldReportStrategyName() {
        assertEquals("similarity_based", selector.getStrategyName());
    }

    private static IGameContext forestNight() {
        return GameContext.builder()
                .withBiomeCategory(BiomeCategory.FOREST)
                .withWeather("rain")
                .withTimeOfDay("night")
                .withDimension("overworld")
                .withUnderground(true)
                .withCurrentActivity("exploring")
                .withHeightBand("stone")
                .withNearbyStructure("mineshaft")
                .withInCombat(false)
                .withNearBoss(false)
                .withHealthLevel("high")
                .build();
    }

    private static StoredAudioTrack stored(String id, IGameContext source, int priority) {
        return StoredAudioTrack.builder(id, "tracks/" + id + ".ogg")
                .withSourceContext(source)
                .withPriority(priority)
                .build();
    }
}
