package com.kerkfleet.aimbientmusic.processing.context;

/**
 * Exception thrown when context gathering operations fail.
 * 
 * This exception indicates that the system was unable to gather
 * the required game context information for processing.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ContextGatheringException extends RuntimeException {

    /**
     * Creates a new ContextGatheringException with the specified message.
     * 
     * @param message the detail message
     */
    public ContextGatheringException(String message) {
        super(message);
    }

    /**
     * Creates a new ContextGatheringException with the specified message and cause.
     * 
     * @param message the detail message
     * @param cause   the cause of this exception
     */
    public ContextGatheringException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Creates a new ContextGatheringException with the specified cause.
     * 
     * @param cause the cause of this exception
     */
    public ContextGatheringException(Throwable cause) {
        super(cause);
    }
}