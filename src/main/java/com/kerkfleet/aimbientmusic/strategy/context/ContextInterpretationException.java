package com.kerkfleet.aimbientmusic.strategy.context;

/**
 * Exception thrown when context interpretation fails.
 * 
 * This exception indicates that a context interpretation strategy
 * was unable to convert raw game state into meaningful context
 * information due to invalid data, missing configuration, or
 * other interpretation errors.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ContextInterpretationException extends RuntimeException {

    /**
     * Creates a new exception with the specified message.
     * 
     * @param message the exception message
     */
    public ContextInterpretationException(String message) {
        super(message);
    }

    /**
     * Creates a new exception with the specified message and cause.
     * 
     * @param message the exception message
     * @param cause   the underlying cause
     */
    public ContextInterpretationException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Creates a new exception with the specified cause.
     * 
     * @param cause the underlying cause
     */
    public ContextInterpretationException(Throwable cause) {
        super(cause);
    }
}
