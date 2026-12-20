package com.kerkfleet.aimbientmusic.processing.context;

/**
 * Exception thrown when context building fails.
 * 
 * This exception indicates that the context builder was unable
 * to convert raw game state into a complete game context due to
 * missing strategies, invalid data, configuration errors, or
 * other context building failures.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ContextBuildingException extends RuntimeException {

    /**
     * Creates a new exception with the specified message.
     * 
     * @param message the exception message
     */
    public ContextBuildingException(String message) {
        super(message);
    }

    /**
     * Creates a new exception with the specified message and cause.
     * 
     * @param message the exception message
     * @param cause   the underlying cause
     */
    public ContextBuildingException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Creates a new exception with the specified cause.
     * 
     * @param cause the underlying cause
     */
    public ContextBuildingException(Throwable cause) {
        super(cause);
    }
}
