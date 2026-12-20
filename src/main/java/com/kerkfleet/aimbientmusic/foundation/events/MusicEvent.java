package com.kerkfleet.aimbientmusic.foundation.events;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Base class for all music-related events in the AImbient Music system.
 * 
 * This class provides common functionality for all events including:
 * - Unique identification
 * - Timestamp tracking
 * - Immutability guarantees
 * 
 * All events MUST be immutable to ensure thread safety and prevent
 * accidental modification during event processing.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public abstract class MusicEvent {

    private final UUID eventId;
    private final Instant timestamp;
    private final String eventType;

    /**
     * Creates a new music event with a unique ID and current timestamp.
     */
    protected MusicEvent() {
        this.eventId = UUID.randomUUID();
        this.timestamp = Instant.now();
        this.eventType = this.getClass().getSimpleName();
    }

    /**
     * Gets the unique identifier for this event.
     * 
     * @return the event ID
     */
    public final UUID getEventId() {
        return eventId;
    }

    /**
     * Gets the timestamp when this event was created.
     * 
     * @return the event creation timestamp
     */
    public final Instant getTimestamp() {
        return timestamp;
    }

    /**
     * Gets the type name of this event.
     * 
     * @return the event type (class simple name)
     */
    public final String getEventType() {
        return eventType;
    }

    /**
     * Gets the age of this event in milliseconds.
     * 
     * @return milliseconds since event creation
     */
    public final long getAgeMillis() {
        return System.currentTimeMillis() - timestamp.toEpochMilli();
    }

    /**
     * Checks if this event is older than the specified age in milliseconds.
     * 
     * @param maxAgeMillis the maximum age threshold
     * @return true if event is older than threshold
     */
    public final boolean isOlderThan(long maxAgeMillis) {
        return getAgeMillis() > maxAgeMillis;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null || getClass() != obj.getClass()) {
            return false;
        }

        MusicEvent that = (MusicEvent) obj;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }

    @Override
    public String toString() {
        return String.format("%s{id=%s, timestamp=%s}",
                eventType,
                eventId.toString().substring(0, 8),
                timestamp);
    }
}
