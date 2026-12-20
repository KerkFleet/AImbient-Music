package com.kerkfleet.aimbientmusic.processing.context;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.strategy.context.ActivityDetectionResult;
import com.kerkfleet.aimbientmusic.strategy.context.HeightBandResult;
import com.kerkfleet.aimbientmusic.strategy.context.IActivityDetectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.IBiomeCategorizationStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.ICombatDetectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.IHeightBandStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.IUndergroundDetectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.UndergroundDetectionResult;

/**
 * Critical health is strictly below the configured percentage, and the numeric
 * fraction is stored for the hysteresis exit.
 */
class ContextBuilderHealthTest {

    private IConfigurationManager configManager;
    private ContextBuilder builder;

    ContextBuilderHealthTest() {
        initialize();
    }

    @BeforeEach
    void setUp() {
        initialize();
    }

    @SuppressWarnings("unchecked")
    private void initialize() {
        IHeightBandStrategy heightBandStrategy = mock(IHeightBandStrategy.class);
        IUndergroundDetectionStrategy undergroundStrategy = mock(IUndergroundDetectionStrategy.class);
        IBiomeCategorizationStrategy biomeStrategy = mock(IBiomeCategorizationStrategy.class);
        ICombatDetectionStrategy combatStrategy = mock(ICombatDetectionStrategy.class);
        IActivityDetectionStrategy activityStrategy = mock(IActivityDetectionStrategy.class);
        configManager = mock(IConfigurationManager.class);

        when(configManager.getConfig(any())).thenAnswer(invocation -> {
            ConfigPath<?> path = invocation.getArgument(0);
            return path.getDefaultValue();
        });
        when(heightBandStrategy.canInterpret(any())).thenReturn(true);
        when(undergroundStrategy.canInterpret(any())).thenReturn(true);
        when(biomeStrategy.canInterpret(any())).thenReturn(true);
        when(combatStrategy.canInterpret(any())).thenReturn(true);
        when(activityStrategy.canInterpret(any())).thenReturn(true);
        when(heightBandStrategy.interpretContext(any()))
                .thenReturn(new HeightBandResult("surface", "surface", 64));
        when(undergroundStrategy.interpretContext(any())).thenReturn(
                new UndergroundDetectionResult(false, "surface", 0.0, "test", true, 64, 15));
        when(biomeStrategy.interpretContext(any())).thenThrow(new IllegalStateException("unused"));
        when(combatStrategy.interpretContext(any())).thenThrow(new IllegalStateException("unused"));
        when(activityStrategy.detectActivity(any())).thenReturn(new ActivityDetectionResult("idle", 1.0));

        builder = new ContextBuilder(
                heightBandStrategy,
                undergroundStrategy,
                biomeStrategy,
                combatStrategy,
                activityStrategy,
                configManager);
    }

    @Test
    @DisplayName("Should keep exactly 30 percent out of critical health")
    void shouldKeepExactThresholdOutOfCritical() {
        IGameContext context = builder.buildContext(gameState(6f, 20f, 1));

        assertEquals("low", context.getHealthLevel());
        assertEquals(0.3d, context.getHealthFraction(), 1.0e-9);
    }

    @Test
    @DisplayName("Should call health below 30 percent critical")
    void shouldCallHealthBelowThresholdCritical() {
        IGameContext context = builder.buildContext(gameState(5f, 20f, 2));

        assertEquals("critical", context.getHealthLevel());
        assertEquals(0.25d, context.getHealthFraction(), 1.0e-9);
    }

    @Test
    @DisplayName("Should keep 5.5 hearts in the medium band with its real fraction")
    void shouldKeepFiveAndAHalfHeartsMedium() {
        IGameContext context = builder.buildContext(gameState(11f, 20f, 3));

        assertEquals("medium", context.getHealthLevel());
        assertEquals(0.55d, context.getHealthFraction(), 1.0e-9);
    }

    @Test
    @DisplayName("Should read the configured critical health percentage")
    void shouldReadConfiguredCriticalPercentage() {
        when(configManager.getConfig(MusicConfigDefaults.HeightBands.CRITICAL_HEALTH_PERCENTAGE))
                .thenReturn(0.4d);

        IGameContext below = builder.buildContext(gameState(7f, 20f, 4));
        IGameContext exact = builder.buildContext(gameState(8f, 20f, 5));

        assertEquals("critical", below.getHealthLevel());
        assertEquals("low", exact.getHealthLevel());
    }

    @Test
    @DisplayName("Should omit the fraction when max health is not positive")
    void shouldOmitFractionWhenMaxHealthIsNotPositive() {
        IGameContext context = builder.buildContext(gameState(6f, 0f, 6));

        assertEquals("unknown", context.getHealthLevel());
        assertNull(context.getHealthFraction());
    }

    private static IGameState gameState(float health, float maxHealth, int hash) {
        IGameState gameState = mock(IGameState.class);
        when(gameState.isValid()).thenReturn(true);
        when(gameState.getHealth()).thenReturn(health);
        when(gameState.getMaxHealth()).thenReturn(maxHealth);
        when(gameState.getStateHash()).thenReturn(hash);
        when(gameState.getDimensionId()).thenReturn("minecraft:overworld");
        when(gameState.getArmorItems()).thenReturn(List.of());
        when(gameState.getNearbyStructures()).thenReturn(List.of());
        when(gameState.getGameTime()).thenReturn(6_000L);
        return gameState;
    }
}
