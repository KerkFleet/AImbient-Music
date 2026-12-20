package com.kerkfleet.aimbientmusic.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ITrigger;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;

/**
 * Tests the trigger priority and preemption defaults other slices consume.
 */
class TriggerContractTest {

    @Test
    @DisplayName("Default trigger is not preemptive")
    void defaultTriggerIsNotPreemptive() {
        ITrigger trigger = new SilentTrigger();
        assertFalse(trigger.isPreemptive());
    }

    @Test
    @DisplayName("An override can mark a trigger preemptive")
    void overrideCanBePreemptive() {
        ITrigger trigger = new SilentTrigger() {
            @Override
            public boolean isPreemptive() {
                return true;
            }
        };
        assertTrue(trigger.isPreemptive());
    }

    @Test
    @DisplayName("Default priorities match the trigger table")
    void prioritiesMatchTable() {
        assertEquals(100, TriggerType.BOSS_PROXIMITY.getDefaultPriority());
        assertEquals(80, TriggerType.COMBAT_START.getDefaultPriority());
        assertEquals(70, TriggerType.CRITICAL_HEALTH.getDefaultPriority());
        assertEquals(60, TriggerType.DIMENSION_CHANGE.getDefaultPriority());
        assertEquals(40, TriggerType.STRUCTURE_DISCOVERY.getDefaultPriority());
        assertEquals(30, TriggerType.BIOME_CHANGE.getDefaultPriority());
        assertEquals(20, TriggerType.HEIGHT_CHANGE.getDefaultPriority());
        assertEquals(15, TriggerType.WEATHER_CHANGE.getDefaultPriority());
        assertEquals(10, TriggerType.TIME_CHANGE.getDefaultPriority());
        assertTrue(TriggerType.BOSS_PROXIMITY.getDefaultPriority() > TriggerType.COMBAT_START.getDefaultPriority());
        assertTrue(TriggerType.COMBAT_START.getDefaultPriority() > TriggerType.TIME_CHANGE.getDefaultPriority());
    }

    /**
     * Minimal trigger that keeps the interface default for preemption.
     */
    private static class SilentTrigger implements ITrigger {
        @Override
        public TriggerType getType() {
            return TriggerType.BIOME_CHANGE;
        }

        @Override
        public double getStrength() {
            return 1.0;
        }

        @Override
        public double getProbability() {
            return 0.1;
        }

        @Override
        public String getDescription() {
            return "test";
        }

        @Override
        public String getChangedProperty() {
            return "biomeCategory";
        }

        @Override
        public String getPreviousValue() {
            return "forest";
        }

        @Override
        public String getCurrentValue() {
            return "desert";
        }

        @Override
        public long getTimestamp() {
            return 0L;
        }

        @Override
        public boolean shouldStopCurrentMusic() {
            return false;
        }

        @Override
        public boolean shouldStartNewMusic() {
            return true;
        }

        @Override
        public int getPriority() {
            return getType().getDefaultPriority();
        }
    }
}
