package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Single-tick danger reads and reason priority.
 */
class DangerSignalsTest {

    @Test
    @DisplayName("Health at 30 percent of real max health is danger")
    void healthAtThirtyPercentIsDanger() {
        DangerSignals.Result critical = DangerSignals.classify(
                12.0f, 40.0f, false, 300, false, false);
        DangerSignals.Result safe = DangerSignals.classify(
                13.0f, 40.0f, false, 300, false, false);

        assertTrue(critical.inDanger());
        assertEquals("low_health", critical.reason());
        assertFalse(safe.inDanger());
        assertEquals("", safe.reason());
    }

    @Test
    @DisplayName("Low air underwater, fire, and freezing each mark danger")
    void drowningFireAndFreezingAreDanger() {
        DangerSignals.Result drowning = DangerSignals.classify(
                20.0f, 20.0f, true, 99, false, false);
        DangerSignals.Result fire = DangerSignals.classify(
                20.0f, 20.0f, false, 300, true, false);
        DangerSignals.Result freezing = DangerSignals.classify(
                20.0f, 20.0f, false, 300, false, true);
        DangerSignals.Result none = DangerSignals.classify(
                20.0f, 20.0f, false, 300, false, false);

        assertTrue(drowning.inDanger());
        assertEquals("drowning", drowning.reason());
        assertTrue(fire.inDanger());
        assertEquals("on_fire", fire.reason());
        assertTrue(freezing.inDanger());
        assertEquals("freezing", freezing.reason());
        assertFalse(none.inDanger());
    }

    @Test
    @DisplayName("Danger reason priority is low health, then drowning, fire, freezing")
    void dangerReasonUsesLockedPriority() {
        DangerSignals.Result all = DangerSignals.classify(
                6.0f, 20.0f, true, 10, true, true);
        DangerSignals.Result noHealth = DangerSignals.classify(
                20.0f, 20.0f, true, 10, true, true);

        assertEquals("low_health", all.reason());
        assertEquals("drowning", noHealth.reason());
    }

    @Test
    @DisplayName("Danger does not change the ambient lane")
    void dangerDoesNotChangeLane() {
        ContextFingerprint tags = new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null,
                "",
                ContextFingerprint.ENVIRONMENT_SURFACE,
                null,
                "",
                false,
                false,
                false,
                false,
                false,
                false,
                true,
                "low_health",
                null);
        TrackRequest request = new TrackRequest(
                tags, TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);

        assertTrue(tags.inDanger());
        assertEquals(PlaybackPriority.AMBIENT, request.priority());
        assertFalse(tags.nearBoss());
        assertFalse(tags.inCombat());
        assertFalse(request.context().nearBoss());
        assertFalse(request.context().inCombat());
    }
}
