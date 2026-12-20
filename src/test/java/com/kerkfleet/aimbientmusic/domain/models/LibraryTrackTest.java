package com.kerkfleet.aimbientmusic.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link LibraryTrack}.
 *
 * @author KerkFleet
 */
class LibraryTrackTest {

    @Test
    @DisplayName("local marks a user-provided track that must never be evicted")
    void localMeansUserProvidedAndNeverEvicted() {
        ContextFingerprint tags = new ContextFingerprint(
                "overworld",
                "minecraft:plains",
                Set.of(),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
        LibraryTrack localTrack = new LibraryTrack(
                "user-1",
                Path.of("config/aimbient-music/tracks/user-1.ogg"),
                95_000L,
                TrackLengthBucket.MEDIUM,
                tags,
                false,
                true);
        LibraryTrack cachedRemote = new LibraryTrack(
                "remote-1",
                Path.of("config/aimbient-music/tracks/remote-1.ogg"),
                95_000L,
                TrackLengthBucket.MEDIUM,
                tags,
                false,
                false);

        assertTrue(localTrack.local());
        assertFalse(localTrack.pinned());
        assertFalse(cachedRemote.local());
        assertEquals("user-1", localTrack.id());
        assertEquals(TrackLengthBucket.MEDIUM, localTrack.bucket());
        assertEquals(tags, localTrack.tags());
    }
}
