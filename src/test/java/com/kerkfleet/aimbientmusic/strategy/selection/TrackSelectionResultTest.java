package com.kerkfleet.aimbientmusic.strategy.selection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.StoredAudioTrack;

/**
 * Tests for track selection results.
 *
 * @author KerkFleet
 */
class TrackSelectionResultTest {

    @Test
    @DisplayName("Should describe generate and reuse results")
    void shouldDescribeActions() {
        StoredAudioTrack track = StoredAudioTrack.builder("one", "tracks/one.ogg").build();

        TrackSelectionResult generate = TrackSelectionResult.generate(Double.NaN, null);
        TrackSelectionResult reuse = TrackSelectionResult.reuse(track, 0.8, "match");

        assertTrue(generate.shouldGenerate());
        assertTrue(generate.getTrack().isEmpty());
        assertEquals(0.0, generate.getSimilarity(), 0.0);
        assertEquals("", generate.getReason());
        assertTrue(reuse.isReuse());
        assertEquals(track, reuse.getTrack().orElseThrow());
        assertEquals(reuse, TrackSelectionResult.reuse(track, 0.8, "match"));
    }

    @Test
    @DisplayName("Should reject a reuse result without a track")
    void shouldRejectReuseWithoutTrack() {
        assertThrows(NullPointerException.class, () -> TrackSelectionResult.reuse(null, 1.0, "missing"));
    }
}
