package com.kerkfleet.aimbientmusic.domain.exceptions;

/**
 * Base exception class for all AImbient Music system exceptions.
 * 
 * This serves as the root exception type for the music system,
 * allowing for consistent exception handling across all layers.
 * Part of the Domain Layer exceptions.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class MusicException extends Exception {

    /**
     * Creates a new MusicException with a message.
     * 
     * @param message the exception message
     */
    public MusicException(String message) {
        super(message);
    }

    /**
     * Creates a new MusicException with a message and cause.
     * 
     * @param message the exception message
     * @param cause   the underlying cause
     */
    public MusicException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Creates a new MusicException with a cause.
     * 
     * @param cause the underlying cause
     */
    public MusicException(Throwable cause) {
        super(cause);
    }

    /**
     * Creates a new MusicException.
     */
    public MusicException() {
        super();
    }
}
