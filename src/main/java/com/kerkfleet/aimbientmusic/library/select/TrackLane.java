package com.kerkfleet.aimbientmusic.library.select;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Hard musical lane for a request or a library candidate.
 *
 * {@code BOSS} wins over {@code COMBAT}, which wins over {@code AMBIENT}.
 */
enum TrackLane {
    BOSS,
    COMBAT,
    AMBIENT;

    /**
     * Request lane: boss priority or {@code nearBoss}, else combat, else ambient.
     *
     * @param request selection request
     * @return request lane
     */
    static TrackLane ofRequest(TrackRequest request) {
        if (request.priority() == PlaybackPriority.BOSS || request.context().nearBoss()) {
            return BOSS;
        }
        if (request.priority() == PlaybackPriority.COMBAT || request.context().inCombat()) {
            return COMBAT;
        }
        return AMBIENT;
    }

    /**
     * Candidate lane from tags: boss, else combat, else ambient.
     *
     * @param tags candidate fingerprint
     * @return candidate lane
     */
    static TrackLane ofCandidate(ContextFingerprint tags) {
        if (tags == null) {
            return AMBIENT;
        }
        if (tags.nearBoss() || AsciiText.equalsIgnoreCase(tags.activity(), "boss")) {
            return BOSS;
        }
        if (tags.inCombat() || AsciiText.equalsIgnoreCase(tags.activity(), "combat")) {
            return COMBAT;
        }
        return AMBIENT;
    }
}
