package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Director fingerprint copies Phase 1c location and atmosphere fields.
 */
class LocationFingerprintPopulationTest {

    @Test
    @DisplayName("Fingerprint carries environment, flags, temperature, and precipitation")
    void fingerprintCarriesLocationAndAtmosphereFields() {
        DirectorHarness harness = new DirectorHarness(
                5L,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS));
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;

        ContextSnapshot cave = Snapshots.builder()
                .underground(true)
                .environment(ContextFingerprint.ENVIRONMENT_CAVE)
                .y(-20)
                .biomeTemperature(0.2f)
                .biomePrecipitation("snow")
                .deepUnderground(true)
                .highAltitude(false)
                .sheltered(false)
                .build();
        harness.observe(cave);
        harness.hold(cave, ContextStabilizer.UNDERGROUND_DWELL_MILLIS);
        harness.completeEntryDelay();

        TrackRequest request = harness.library.requests.get(harness.library.requests.size() - 1);
        ContextFingerprint fingerprint = request.context();
        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, fingerprint.environment());
        assertTrue(fingerprint.underground());
        assertTrue(fingerprint.deepUnderground());
        assertFalse(fingerprint.highAltitude());
        assertFalse(fingerprint.sheltered());
        assertEquals((double) 0.2f, fingerprint.biomeTemperature());
        assertEquals("snow", fingerprint.biomePrecipitation());
        assertFalse(fingerprint.bossBarActive());
        assertEquals("", fingerprint.bossEntityId());
    }
}
