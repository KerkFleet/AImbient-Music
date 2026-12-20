package com.kerkfleet.aimbientmusic.library;

import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Neutral tags for untagged imported tracks. They match as general ambient.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
final class NeutralTags {

    static final ContextFingerprint INSTANCE = new ContextFingerprint(
            "",
            "",
            Set.of(),
            false,
            "",
            "",
            "",
            false,
            false,
            null);

    private NeutralTags() {
    }
}
