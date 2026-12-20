package com.kerkfleet.aimbientmusic.strategy.context;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Combat entry for a single mob, and weapon ids that must not match by substring.
 */
class CombatDetectionStrategyTest {

    private IGameState gameState;
    private CombatDetectionStrategy strategy;

    CombatDetectionStrategyTest() {
        initialize();
    }

    @BeforeEach
    void setUp() {
        initialize();
    }

    @SuppressWarnings("unchecked")
    private void initialize() {
        IConfigurationManager configManager = mock(IConfigurationManager.class);
        when(configManager.getConfig(any())).thenAnswer(invocation -> {
            ConfigPath<?> path = invocation.getArgument(0);
            return path.getDefaultValue();
        });
        strategy = new CombatDetectionStrategy(configManager);
        gameState = mock(IGameState.class);
        when(gameState.getMobsTargetingPlayer()).thenReturn(0);
        when(gameState.getNearbyBossEntities()).thenReturn(List.of());
        when(gameState.getTimeSinceLastDamage()).thenReturn(-1L);
        when(gameState.getTimeSinceLastAttack()).thenReturn(-1L);
        when(gameState.getMainHandItem()).thenReturn("minecraft:air");
    }

    @Test
    @DisplayName("Should count a one-mob fight when damage and an attack are both recent")
    void shouldCountOneMobFightWithBothExchanges() {
        when(gameState.getMobsTargetingPlayer()).thenReturn(1);
        when(gameState.getTimeSinceLastDamage()).thenReturn(100L);
        when(gameState.getTimeSinceLastAttack()).thenReturn(200L);

        assertTrue(strategy.isRule3Combat(gameState));
        assertTrue(strategy.isInCombat(gameState));
    }

    @Test
    @DisplayName("Should ignore a single recent hurt without an attack")
    void shouldIgnoreDamageWithoutAnAttack() {
        when(gameState.getMobsTargetingPlayer()).thenReturn(1);
        when(gameState.getTimeSinceLastDamage()).thenReturn(100L);
        when(gameState.getTimeSinceLastAttack()).thenReturn(-1L);

        assertFalse(strategy.hasMultipleDamageExchanges(gameState));
        assertFalse(strategy.isInCombat(gameState));
    }

    @Test
    @DisplayName("Should not treat a pickaxe as an axe or a bowl as a bow")
    void shouldMatchWeaponTokens() {
        when(gameState.getMobsTargetingPlayer()).thenReturn(3);

        when(gameState.getMainHandItem()).thenReturn("minecraft:iron_pickaxe");
        assertFalse(strategy.hasWeaponEquipped(gameState));
        assertFalse(strategy.isInCombat(gameState));

        when(gameState.getMainHandItem()).thenReturn("minecraft:bowl");
        assertFalse(strategy.hasWeaponEquipped(gameState));
        assertFalse(strategy.isInCombat(gameState));

        when(gameState.getMainHandItem()).thenReturn("minecraft:iron_sword");
        assertTrue(strategy.hasWeaponEquipped(gameState));
        assertTrue(strategy.isInCombat(gameState));

        when(gameState.getMainHandItem()).thenReturn("minecraft:bow");
        assertTrue(strategy.isInCombat(gameState));

        when(gameState.getMainHandItem()).thenReturn("minecraft:iron_axe");
        assertTrue(strategy.isInCombat(gameState));
    }
}
