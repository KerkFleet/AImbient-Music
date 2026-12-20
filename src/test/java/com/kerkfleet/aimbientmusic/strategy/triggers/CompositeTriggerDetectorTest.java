package com.kerkfleet.aimbientmusic.strategy.triggers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.ITrigger;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;

/**
 * Tests that the composite keeps the single highest-priority trigger.
 */
class CompositeTriggerDetectorTest {

    private IConfigurationManager configManager;
    private CompositeTriggerDetector detector;

    CompositeTriggerDetectorTest() {
        initialize();
    }

    @BeforeEach
    void setUp() {
        initialize();
    }

    private void initialize() {
        configManager = configReturningDefaults();
        detector = new CompositeTriggerDetector(configManager);
    }

    @Test
    @DisplayName("Should reject a null configuration manager")
    void shouldRejectNullConfig() {
        assertThrows(NullPointerException.class, () -> new CompositeTriggerDetector(null));
    }

    @Test
    @DisplayName("Should register all nine detectors")
    void shouldRegisterNineDetectors() {
        assertEquals(9, detector.getDetectors().size());
    }

    @Test
    @DisplayName("Boss wins over biome when both change in one tick")
    void bossWinsOverBiome() {
        Optional<ITrigger> selected = detector.selectHighestPriority(List.of(
                new ObservedChange("biomeCategory", BiomeCategory.FOREST, BiomeCategory.DESERT),
                new ObservedChange("nearBoss", false, true)));

        assertTrue(selected.isPresent());
        assertEquals(TriggerType.BOSS_PROXIMITY, selected.get().getType());
        assertEquals(100, selected.get().getPriority());
    }

    @Test
    @DisplayName("A quiet higher-priority trigger yields to the next match")
    void quietBossYieldsToCombat() {
        CompositeTriggerDetector quietBoss = new CompositeTriggerDetector(
                configWith(MusicConfigDefaults.Triggers.BOSS_PROXIMITY_PROBABILITY, 0.0d));

        Optional<ITrigger> selected = quietBoss.selectHighestPriority(List.of(
                new ObservedChange("nearBoss", false, true),
                new ObservedChange("inCombat", false, true),
                new ObservedChange("biomeCategory", BiomeCategory.FOREST, BiomeCategory.DESERT)));

        assertTrue(selected.isPresent());
        assertEquals(TriggerType.COMBAT_START, selected.get().getType());
        assertEquals(80, selected.get().getPriority());
    }

    @Test
    @DisplayName("Empty, null, and non-firing changes select nothing")
    void emptyChangesSelectNothing() {
        assertTrue(detector.selectHighestPriority(List.of()).isEmpty());
        assertTrue(detector.selectHighestPriority(null).isEmpty());
        assertTrue(detector.selectHighestPriority(java.util.Arrays.asList(
                (ObservedChange) null,
                new ObservedChange("timeOfDay", "dawn", "day"),
                new ObservedChange("inCombat", true, false),
                new ObservedChange("unknown", "a", "b"))).isEmpty());
    }

    @SuppressWarnings("unchecked")
    private static IConfigurationManager configReturningDefaults() {
        IConfigurationManager configManager = mock(IConfigurationManager.class);
        when(configManager.getConfig(any())).thenAnswer(invocation -> {
            ConfigPath<?> path = invocation.getArgument(0);
            return path.getDefaultValue();
        });
        return configManager;
    }

    @SuppressWarnings("unchecked")
    private static IConfigurationManager configWith(ConfigPath<?> override, Object value) {
        IConfigurationManager configManager = mock(IConfigurationManager.class);
        when(configManager.getConfig(any())).thenAnswer(invocation -> {
            ConfigPath<?> path = invocation.getArgument(0);
            if (override.equals(path)) {
                return value;
            }
            return path.getDefaultValue();
        });
        return configManager;
    }
}
