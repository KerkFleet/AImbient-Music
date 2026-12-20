package com.kerkfleet.aimbientmusic.strategy.probability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Contract checks for {@link IProbabilityStrategy}.
 *
 * @author KerkFleet
 */
class IProbabilityStrategyTest {

    @Test
    @DisplayName("Should honor quiet, certain, and ordinary rolls through the interface")
    void shouldHonorRollContract() {
        IProbabilityStrategy strategy = new FixedStrategy(0.25);

        assertFalse(strategy.rollForPlayback(0.0));
        assertFalse(strategy.rollForPlayback(Double.NaN));
        assertTrue(strategy.rollForPlayback(1.0));
        assertTrue(strategy.rollForPlayback(0.5));
        assertFalse(strategy.rollForPlayback(0.2));
        assertFalse(strategy.rollForNewGeneration(0.0));
        assertTrue(strategy.rollForNewGeneration(1.0));
        assertTrue(strategy.rollForNewGeneration(0.3));
        assertEquals("fixed", strategy.getStrategyName());
    }

    private static final class FixedStrategy implements IProbabilityStrategy {
        private final double draw;

        private FixedStrategy(double draw) {
            this.draw = draw;
        }

        @Override
        public boolean rollForPlayback(double triggerProbability) {
            return rollForPlayback(triggerProbability, ProbabilityContext.none());
        }

        @Override
        public boolean rollForPlayback(double triggerProbability, ProbabilityContext context) {
            if (Double.isNaN(triggerProbability) || triggerProbability <= 0.0) {
                return false;
            }
            if (triggerProbability >= 1.0) {
                return true;
            }
            return draw < triggerProbability;
        }

        @Override
        public boolean rollForNewGeneration(double newGenerationProbability) {
            if (Double.isNaN(newGenerationProbability) || newGenerationProbability <= 0.0) {
                return false;
            }
            if (newGenerationProbability >= 1.0) {
                return true;
            }
            return draw < newGenerationProbability;
        }

        @Override
        public String getStrategyName() {
            return "fixed";
        }
    }
}
