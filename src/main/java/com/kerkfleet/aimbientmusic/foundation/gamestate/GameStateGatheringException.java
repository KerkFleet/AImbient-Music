package com.kerkfleet.aimbientmusic.foundation.gamestate;

/**
 * Exception thrown when game state gathering fails.
 * 
 * This exception indicates that the game state gatherer was unable
 * to collect the required raw game state data from the game engine.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class GameStateGatheringException extends RuntimeException {

    /**
     * Creates a new exception with the specified message.
     * 
     * @param message the exception message
     */
    public GameStateGatheringException(String message) {
        super(message);
    }

    /**
     * Creates a new exception with the specified message and cause.
     * 
     * @param message the exception message
     * @param cause   the underlying cause
     */
    public GameStateGatheringException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Creates a new exception with the specified cause.
     * 
     * @param cause the underlying cause
     */
    public GameStateGatheringException(Throwable cause) {
        super(cause);
    }
}
