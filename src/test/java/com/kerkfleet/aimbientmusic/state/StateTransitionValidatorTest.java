package com.kerkfleet.aimbientmusic.state;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests the cooldown-restore transition added for preemption.
 */
class StateTransitionValidatorTest {

    private StateTransitionValidator validator;

    StateTransitionValidatorTest() {
        validator = new StateTransitionValidator();
    }

    @BeforeEach
    void setUp() {
        validator = new StateTransitionValidator();
    }

    @Test
    @DisplayName("Evaluating states can return to cooldown waiting")
    void evaluatingCanReturnToCooldown() {
        assertTrue(validator.isTransitionAllowed(
                MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN,
                MusicState.IDLE_COOLDOWN_WAITING));
        assertTrue(validator.isTransitionAllowed(
                MusicState.ACTIVE_EVALUATING_ROLLING_PROBABILITY,
                MusicState.IDLE_COOLDOWN_WAITING));
        assertTrue(validator.isTransitionAllowed(
                MusicState.ACTIVE_EVALUATING_SELECTING_TRACK,
                MusicState.IDLE_COOLDOWN_WAITING));
    }

    @Test
    @DisplayName("Evaluating states can still return to monitoring")
    void evaluatingCanReturnToMonitoring() {
        assertTrue(validator.isTransitionAllowed(
                MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN,
                MusicState.IDLE_MONITORING));
        assertTrue(validator.isTransitionAllowed(
                MusicState.ACTIVE_EVALUATING_SELECTING_TRACK,
                MusicState.IDLE_MONITORING));
    }

    @Test
    @DisplayName("Playing audio cannot jump back into cooldown evaluation")
    void playingCannotStartEvaluation() {
        assertFalse(validator.isTransitionAllowed(
                MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE,
                MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN));
    }
}
