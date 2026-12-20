package com.kerkfleet.aimbientmusic.foundation.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackAction;

/**
 * Unit tests for TrackPlaybackEvent.
 * 
 * Tests the specific functionality of track playback events including:
 * - Event creation and validation
 * - Playback action handling
 * - Volume validation
 * - Success/failure tracking
 * - Action classification methods
 * 
 * @author KerkFleet
 */
class TrackPlaybackEventTest {

    private TestAudioTrack testTrack;

    @BeforeEach
    void setUp() {
        testTrack = new TestAudioTrack();
    }

    @Test
    @DisplayName("Should create successful event with track, action, and volume")
    void shouldCreateSuccessfulEventWithTrackActionAndVolume() {
        // Act
        TrackPlaybackEvent event = new TrackPlaybackEvent(
                testTrack,
                PlaybackAction.PLAY,
                0.8f);

        // Assert
        assertEquals(testTrack, event.getTrack());
        assertEquals(PlaybackAction.PLAY, event.getAction());
        assertEquals(0.8f, event.getVolume(), 0.001f);
        assertTrue(event.isSuccessful());
        assertNull(event.getErrorMessage());
        assertTrue(event.isTrackStarting());
        assertFalse(event.isTrackStopping());
    }

    @Test
    @DisplayName("Should create event with failure and error message")
    void shouldCreateEventWithFailureAndErrorMessage() {
        // Act
        TrackPlaybackEvent event = new TrackPlaybackEvent(
                testTrack,
                PlaybackAction.STOP,
                0.5f,
                false,
                "Playback device unavailable");

        // Assert
        assertEquals(testTrack, event.getTrack());
        assertEquals(PlaybackAction.STOP, event.getAction());
        assertEquals(0.5f, event.getVolume(), 0.001f);
        assertFalse(event.isSuccessful());
        assertEquals("Playback device unavailable", event.getErrorMessage());
        assertFalse(event.isTrackStarting());
        assertTrue(event.isTrackStopping());
    }

    @Test
    @DisplayName("Should throw exception for null track")
    void shouldThrowExceptionForNullTrack() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new TrackPlaybackEvent(null, PlaybackAction.PLAY, 0.5f),
                "Should throw IllegalArgumentException for null track");
        assertEquals("Track cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should throw exception for null action")
    void shouldThrowExceptionForNullAction() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new TrackPlaybackEvent(testTrack, null, 0.5f),
                "Should throw IllegalArgumentException for null action");
        assertEquals("Action cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should throw exception for volume below 0.0")
    void shouldThrowExceptionForVolumeBelowZero() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new TrackPlaybackEvent(testTrack, PlaybackAction.PLAY, -0.1f),
                "Should throw IllegalArgumentException for negative volume");
        assertEquals("Volume must be between 0.0 and 1.0", exception.getMessage());
    }

    @Test
    @DisplayName("Should throw exception for volume above 1.0")
    void shouldThrowExceptionForVolumeAboveOne() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new TrackPlaybackEvent(testTrack, PlaybackAction.PLAY, 1.1f),
                "Should throw IllegalArgumentException for volume above 1.0");
        assertEquals("Volume must be between 0.0 and 1.0", exception.getMessage());
    }

    @Test
    @DisplayName("Should handle edge volume values")
    void shouldHandleEdgeVolumeValues() {
        // Act & Assert - Should not throw exceptions
        TrackPlaybackEvent event1 = new TrackPlaybackEvent(testTrack, PlaybackAction.PLAY, 0.0f);
        TrackPlaybackEvent event2 = new TrackPlaybackEvent(testTrack, PlaybackAction.PLAY, 1.0f);

        assertEquals(0.0f, event1.getVolume(), 0.001f);
        assertEquals(1.0f, event2.getVolume(), 0.001f);
    }

    @Test
    @DisplayName("Should correctly identify track starting actions")
    void shouldCorrectlyIdentifyTrackStartingActions() {
        TrackPlaybackEvent playEvent = new TrackPlaybackEvent(testTrack, PlaybackAction.PLAY, 0.5f);
        TrackPlaybackEvent resumeEvent = new TrackPlaybackEvent(testTrack, PlaybackAction.RESUME, 0.5f);
        TrackPlaybackEvent fadeInEvent = new TrackPlaybackEvent(testTrack, PlaybackAction.FADE_IN, 0.5f);
        TrackPlaybackEvent stopEvent = new TrackPlaybackEvent(testTrack, PlaybackAction.STOP, 0.5f);
        TrackPlaybackEvent volumeEvent = new TrackPlaybackEvent(testTrack, PlaybackAction.VOLUME_CHANGE, 0.5f);

        // Assert
        assertTrue(playEvent.isTrackStarting());
        assertTrue(resumeEvent.isTrackStarting());
        assertFalse(fadeInEvent.isTrackStarting()); // FADE_IN is not considered starting in the event logic
        assertFalse(stopEvent.isTrackStarting());
        assertFalse(volumeEvent.isTrackStarting());
    }

    @Test
    @DisplayName("Should correctly identify track stopping actions")
    void shouldCorrectlyIdentifyTrackStoppingActions() {
        TrackPlaybackEvent stopEvent = new TrackPlaybackEvent(testTrack, PlaybackAction.STOP, 0.5f);
        TrackPlaybackEvent pauseEvent = new TrackPlaybackEvent(testTrack, PlaybackAction.PAUSE, 0.5f);
        TrackPlaybackEvent fadeOutEvent = new TrackPlaybackEvent(testTrack, PlaybackAction.FADE_OUT, 0.5f);
        TrackPlaybackEvent playEvent = new TrackPlaybackEvent(testTrack, PlaybackAction.PLAY, 0.5f);
        TrackPlaybackEvent volumeEvent = new TrackPlaybackEvent(testTrack, PlaybackAction.VOLUME_CHANGE, 0.5f);

        // Assert
        assertTrue(stopEvent.isTrackStopping());
        assertTrue(pauseEvent.isTrackStopping());
        assertFalse(fadeOutEvent.isTrackStopping()); // FADE_OUT is not considered stopping in the event logic
        assertFalse(playEvent.isTrackStopping());
        assertFalse(volumeEvent.isTrackStopping());
    }

    @Test
    @DisplayName("Should handle all playback actions")
    void shouldHandleAllPlaybackActions() {
        // Test all enum values to ensure they work
        for (PlaybackAction action : PlaybackAction.values()) {
            TrackPlaybackEvent event = new TrackPlaybackEvent(testTrack, action, 0.5f);

            assertEquals(testTrack, event.getTrack());
            assertEquals(action, event.getAction());
            assertEquals(0.5f, event.getVolume(), 0.001f);
            assertTrue(event.isSuccessful());
            assertNull(event.getErrorMessage());
        }
    }

    @Test
    @DisplayName("Should provide meaningful toString for successful event")
    void shouldProvideMeaningfulToStringForSuccessfulEvent() {
        // Arrange
        TrackPlaybackEvent event = new TrackPlaybackEvent(
                testTrack,
                PlaybackAction.PLAY,
                0.75f);

        // Act
        String toString = event.toString();

        // Assert
        assertNotNull(toString);
        assertTrue(toString.contains("TrackPlaybackEvent"));
        assertTrue(toString.contains("PLAY"));
        assertTrue(toString.contains("TestAudioTrack"));
        assertTrue(toString.contains("0.75"));
        assertTrue(toString.contains("SUCCESS"));
        assertFalse(toString.contains("error:"));
        assertTrue(toString.contains(event.getEventId().toString().substring(0, 8)));
    }

    @Test
    @DisplayName("Should provide meaningful toString for failed event")
    void shouldProvideMeaningfulToStringForFailedEvent() {
        // Arrange
        TrackPlaybackEvent event = new TrackPlaybackEvent(
                testTrack,
                PlaybackAction.STOP,
                0.25f,
                false,
                "Audio device disconnected");

        // Act
        String toString = event.toString();

        // Assert
        assertNotNull(toString);
        assertTrue(toString.contains("TrackPlaybackEvent"));
        assertTrue(toString.contains("STOP"));
        assertTrue(toString.contains("TestAudioTrack"));
        assertTrue(toString.contains("0.25"));
        assertTrue(toString.contains("FAILED"));
        assertTrue(toString.contains("error: Audio device disconnected"));
        assertTrue(toString.contains(event.getEventId().toString().substring(0, 8)));
    }

    @Test
    @DisplayName("Should be immutable after creation")
    void shouldBeImmutableAfterCreation() {
        // Arrange
        TrackPlaybackEvent event = new TrackPlaybackEvent(
                testTrack,
                PlaybackAction.CROSSFADE,
                0.6f,
                false,
                "Test error");

        IAudioTrack originalTrack = event.getTrack();
        PlaybackAction originalAction = event.getAction();
        float originalVolume = event.getVolume();
        boolean originalSuccessful = event.isSuccessful();
        String originalErrorMessage = event.getErrorMessage();

        // Act - Multiple calls to getters
        IAudioTrack track1 = event.getTrack();
        IAudioTrack track2 = event.getTrack();
        PlaybackAction action1 = event.getAction();
        PlaybackAction action2 = event.getAction();
        float volume1 = event.getVolume();
        float volume2 = event.getVolume();
        boolean successful1 = event.isSuccessful();
        boolean successful2 = event.isSuccessful();
        String errorMessage1 = event.getErrorMessage();
        String errorMessage2 = event.getErrorMessage();

        // Assert
        assertSame(originalTrack, track1);
        assertSame(originalTrack, track2);
        assertSame(originalAction, action1);
        assertSame(originalAction, action2);
        assertEquals(originalVolume, volume1, 0.001f);
        assertEquals(originalVolume, volume2, 0.001f);
        assertEquals(originalSuccessful, successful1);
        assertEquals(originalSuccessful, successful2);
        assertSame(originalErrorMessage, errorMessage1);
        assertSame(originalErrorMessage, errorMessage2);
    }

    @Test
    @DisplayName("Should inherit base event functionality")
    void shouldInheritBaseEventFunctionality() {
        // Act
        TrackPlaybackEvent event = new TrackPlaybackEvent(
                testTrack,
                PlaybackAction.PLAY,
                0.5f);

        // Assert
        assertNotNull(event.getEventId());
        assertNotNull(event.getTimestamp());
        assertTrue(event.getAgeMillis() >= 0);
        assertEquals("TrackPlaybackEvent", event.getEventType());
    }

    @Test
    @DisplayName("Should handle null error message gracefully")
    void shouldHandleNullErrorMessageGracefully() {
        // Act
        TrackPlaybackEvent successfulEvent = new TrackPlaybackEvent(
                testTrack, PlaybackAction.PLAY, 0.5f, true, null);
        TrackPlaybackEvent failedEvent = new TrackPlaybackEvent(
                testTrack, PlaybackAction.STOP, 0.5f, false, null);

        // Assert
        assertNull(successfulEvent.getErrorMessage());
        assertNull(failedEvent.getErrorMessage());
        assertTrue(successfulEvent.isSuccessful());
        assertFalse(failedEvent.isSuccessful());
    }

    /**
     * Test implementation of IAudioTrack.
     */
    private static class TestAudioTrack implements IAudioTrack {
        @Override
        public String getId() {
            return "test-track-123";
        }

        @Override
        public String getName() {
            return "Test Track";
        }

        @Override
        public long getDurationMillis() {
            return 180000;
        } // 3 minutes

        @Override
        public long getSizeBytes() {
            return 5000000;
        } // 5MB

        @Override
        public String getFormat() {
            return "ogg";
        }

        @Override
        public Set<BiomeCategory> getCompatibleBiomes() {
            return Set.of(BiomeCategory.FOREST);
        }

        @Override
        public Set<String> getMoodTags() {
            return Set.of("peaceful", "ambient");
        }

        @Override
        public float getVolume() {
            return 0.8f;
        }

        @Override
        public boolean shouldLoop() {
            return true;
        }

        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public String getAudioPath() {
            return "/test/path/track.ogg";
        }

        @Override
        public long getTimestamp() {
            return System.currentTimeMillis();
        }

        @Override
        public boolean isGenerated() {
            return false;
        }

        @Override
        public int getPriority() {
            return 50;
        }

        @Override
        public double calculateCompatibility(IGameContext context) {
            return 0.8;
        }
    }
}
