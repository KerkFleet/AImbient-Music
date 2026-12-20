package com.kerkfleet.aimbientmusic.strategy.probability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.exceptions.ConfigurationException;

/**
 * Tests for adaptive playback and new-track rolls.
 *
 * @author KerkFleet
 */
class AdaptiveProbabilityStrategyTest {

    @Mock
    private IConfigurationManager configManager;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(configManager.getConfig(MusicConfigDefaults.Probability.BASE_RECENT_ACTIVITY)).thenReturn(0.7);
        when(configManager.getConfig(MusicConfigDefaults.Probability.BASE_TIME_BONUS)).thenReturn(1.3);
        when(configManager.getConfig(MusicConfigDefaults.Probability.BASE_MAX_BONUS)).thenReturn(2.0);
        when(configManager.getConfig(MusicConfigDefaults.Probability.BASE_MIN_PROBABILITY)).thenReturn(0.05);
        when(configManager.getConfig(MusicConfigDefaults.Probability.TIME_BONUS_THRESHOLD_MINUTES)).thenReturn(15);
        when(configManager.getConfig(MusicConfigDefaults.Probability.TIME_BONUS_PER_MINUTE)).thenReturn(0.1);
    }

    @Test
    @DisplayName("Should reject a null configuration manager or draw")
    void shouldRejectNullDependencies() {
        assertThrows(NullPointerException.class, () -> new AdaptiveProbabilityStrategy(null));
        assertThrows(NullPointerException.class, () -> new AdaptiveProbabilityStrategy(configManager, null));
    }

    @Test
    @DisplayName("Should stay quiet for probability 0, negative, and NaN without drawing")
    void shouldStayQuietForDisabledProbabilities() {
        AdaptiveProbabilityStrategy strategy = strategyThatMustNotDraw();

        assertFalse(strategy.rollForPlayback(0.0));
        assertFalse(strategy.rollForPlayback(-0.2));
        assertFalse(strategy.rollForPlayback(Double.NaN));
        assertFalse(strategy.rollForNewGeneration(0.0));
        assertFalse(strategy.rollForNewGeneration(Double.NaN));
        assertFalse(strategy.rollForNewGeneration(-1.0));
    }

    @Test
    @DisplayName("Should always succeed for probability 1 without drawing")
    void shouldAlwaysSucceedForCertainProbability() {
        AdaptiveProbabilityStrategy strategy = strategyThatMustNotDraw();

        assertTrue(strategy.rollForPlayback(1.0));
        assertTrue(strategy.rollForPlayback(1.4));
        assertTrue(strategy.rollForNewGeneration(1.0));
        assertTrue(strategy.rollForNewGeneration(2.0));
    }

    @Test
    @DisplayName("Should play when the draw is below the trigger probability")
    void shouldPlayWhenDrawIsBelowProbability() {
        assertTrue(strategy(0.49).rollForPlayback(0.5));
        assertFalse(strategy(0.5).rollForPlayback(0.5));
        assertTrue(strategy(0.2).rollForNewGeneration(0.3));
        assertFalse(strategy(0.3).rollForNewGeneration(0.3));
    }

    @Test
    @DisplayName("Should lift a small positive probability to the configured floor")
    void shouldApplyMinimumFloorToPositiveProbability() {
        assertTrue(strategy(0.02).rollForPlayback(0.01));
        assertFalse(strategy(0.06).rollForPlayback(0.01));
    }

    @Test
    @DisplayName("Should not lift a zero probability with the floor")
    void shouldNotLiftZeroWithFloor() {
        assertEquals(0.0, strategy(0.0).adjust(0.0, ProbabilityContext.none()), 0.0);
    }

    @Test
    @DisplayName("Should reduce playback probability when activity is recent")
    void shouldReduceProbabilityForRecentActivity() {
        ProbabilityContext recent = ProbabilityContext.of(true, 0.0);

        assertFalse(strategy(0.4).rollForPlayback(0.5, recent));
        assertTrue(strategy(0.3).rollForPlayback(0.5, recent));
    }

    @Test
    @DisplayName("Should raise playback probability after the idle threshold")
    void shouldApplyTimeBonusAfterThreshold() {
        ProbabilityContext idle = ProbabilityContext.of(false, 15.0);

        assertTrue(strategy(0.6).rollForPlayback(0.5, idle));
        assertFalse(strategy(0.7).rollForPlayback(0.5, idle));
        assertFalse(strategy(0.6).rollForPlayback(0.5, ProbabilityContext.of(false, 14.9)));
    }

    @Test
    @DisplayName("Should cap the combined bonus at the configured maximum")
    void shouldCapCombinedBonus() {
        when(configManager.getConfig(MusicConfigDefaults.Probability.BASE_RECENT_ACTIVITY)).thenReturn(3.0);
        ProbabilityContext recent = ProbabilityContext.of(true, 0.0);

        assertTrue(strategyThatMustNotDraw().rollForPlayback(0.9, recent));
    }

    @Test
    @DisplayName("Should use configuration defaults when a value is missing or fails")
    void shouldUseDefaultsWhenConfigIsMissing() {
        when(configManager.getConfig(MusicConfigDefaults.Probability.BASE_RECENT_ACTIVITY))
                .thenThrow(new ConfigurationException("missing"));
        ProbabilityContext recent = ProbabilityContext.of(true, 0.0);

        assertFalse(strategy(0.4).rollForPlayback(0.5, recent));
        assertTrue(strategy(0.3).rollForPlayback(0.5, recent));
    }

    @Test
    @DisplayName("Should treat a null adjustment context as no adjustment")
    void shouldTreatNullContextAsNone() {
        assertTrue(strategy(0.4).rollForPlayback(0.5, null));
        assertFalse(strategy(0.6).rollForPlayback(0.5, null));
    }

    @Test
    @DisplayName("Should report the adaptive strategy name")
    void shouldReportStrategyName() {
        assertEquals("adaptive", strategy(0.0).getStrategyName());
    }

    private AdaptiveProbabilityStrategy strategy(double draw) {
        return new AdaptiveProbabilityStrategy(configManager, () -> draw);
    }

    private AdaptiveProbabilityStrategy strategyThatMustNotDraw() {
        return new AdaptiveProbabilityStrategy(configManager, () -> {
            throw new AssertionError("quiet and certain rolls must not draw");
        });
    }
}
