package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.strategy.context.CombatDetectionStrategy;

/**
 * Live combat music still reads {@code mobsTargetingPlayer} until this path is replaced.
 * The gatherer must keep that field populated from client-safe hostiles.
 */
class LiveCombatTargetingRegressionTest {

    private CombatDetectionStrategy strategy;
    private IGameState gameState;

    LiveCombatTargetingRegressionTest() {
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
        when(gameState.getNearbyBossEntities()).thenReturn(List.of());
        when(gameState.getTimeSinceLastDamage()).thenReturn(-1L);
        when(gameState.getTimeSinceLastAttack()).thenReturn(-1L);
        when(gameState.getMainHandItem()).thenReturn("minecraft:air");
    }

    @Test
    @DisplayName("Five nearby hostiles keep ordinary live combat music working")
    void fiveNearbyHostilesEnterLiveCombat() {
        int targeting = LiveCombatTargeting.targetingCount(5);
        when(gameState.getMobsTargetingPlayer()).thenReturn(targeting);

        assertEquals(5, targeting);
        assertTrue(strategy.isInCombat(gameState));
    }

    @Test
    @DisplayName("No nearby hostiles does not invent live combat")
    void noHostilesStayOutOfLiveCombat() {
        when(gameState.getMobsTargetingPlayer()).thenReturn(LiveCombatTargeting.targetingCount(0));

        assertFalse(strategy.isInCombat(gameState));
    }

    @Test
    @DisplayName("Gatherer feeds live targeting from hostiles and does not call getTarget")
    void gathererKeepsLiveTargetingWithoutGetTarget() throws Exception {
        String gatherer = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/MinecraftGameStateGatherer.java"));

        assertFalse(gatherer.contains(".getTarget("));
        assertFalse(gatherer.contains("targetingCount = 0"));
        assertTrue(gatherer.contains("LiveCombatTargeting.targetingCount"));
    }
}
