package com.kerkfleet.aimbientmusic.library.select;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Local filename and sidecar {@code combat} tags still select the combat lane
 * after unused activity checks are removed from track-length policy.
 */
class TrackLaneCombatTagRegressionTest {

    @Test
    @DisplayName("Filename combat activity still maps to the combat lane")
    void filenameCombatActivitySelectsCombatLane() {
        ContextFingerprint filenameTags = new ContextFingerprint(
                "",
                "",
                Set.of(),
                false,
                "",
                "",
                "combat",
                true,
                false,
                null);

        assertEquals(TrackLane.COMBAT, TrackLane.ofCandidate(filenameTags));
    }

    @Test
    @DisplayName("Sidecar combat activity still maps to the combat lane")
    void sidecarCombatActivitySelectsCombatLane() {
        ContextFingerprint sidecarTags = new ContextFingerprint(
                "",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "day",
                "clear",
                "combat",
                false,
                false,
                null);

        assertEquals(TrackLane.COMBAT, TrackLane.ofCandidate(sidecarTags));
    }
}
