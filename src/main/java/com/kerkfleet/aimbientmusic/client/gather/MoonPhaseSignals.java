package com.kerkfleet.aimbientmusic.client.gather;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Moon phase sent on dawn, dusk, and night. Day contexts omit the value.
 *
 * Vanilla {@code getMoonPhase()} is {@code 0}–{@code 7}. The fingerprint
 * contract accepts {@code 0}–{@code 4} (full moon through new moon). Values
 * outside that range are omitted.
 */
public final class MoonPhaseSignals {

    private MoonPhaseSignals() {
    }

    /**
     * Moon phase to send for {@code timeOfDay}, or null when omitted.
     *
     * @param timeOfDay dawn, day, dusk, or night
     * @param moonPhase value from {@code level.getMoonPhase()}
     * @return phase in {@code 0}–{@code 4}, or null
     */
    public static Integer forTimeOfDay(String timeOfDay, int moonPhase) {
        if (timeOfDay == null || "day".equals(timeOfDay)) {
            return null;
        }
        if (!"dawn".equals(timeOfDay) && !"dusk".equals(timeOfDay) && !"night".equals(timeOfDay)) {
            return null;
        }
        return ContextFingerprint.normalizeMoonPhase(Integer.valueOf(moonPhase));
    }
}
