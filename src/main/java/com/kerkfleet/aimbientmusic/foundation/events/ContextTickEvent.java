package com.kerkfleet.aimbientmusic.foundation.events;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Event published every game tick when context should be gathered and
 * evaluated.
 * 
 * This is the primary driving event for the music algorithm pipeline.
 * It carries the current game context and triggers the evaluation process.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ContextTickEvent extends MusicEvent {

    private final IGameContext gameContext;
    private final long tickNumber;

    /**
     * Creates a new context tick event.
     * 
     * @param gameContext the current game context (must not be null)
     * @param tickNumber  the current tick number
     * @throws IllegalArgumentException if gameContext is null
     */
    public ContextTickEvent(IGameContext gameContext, long tickNumber) {
        super();
        if (gameContext == null) {
            throw new IllegalArgumentException("Game context cannot be null");
        }
        this.gameContext = gameContext;
        this.tickNumber = tickNumber;
    }

    /**
     * Gets the current game context.
     * 
     * @return the game context
     */
    public IGameContext getGameContext() {
        return gameContext;
    }

    /**
     * Gets the current tick number.
     * 
     * @return the tick number
     */
    public long getTickNumber() {
        return tickNumber;
    }

    @Override
    public String toString() {
        return String.format("ContextTickEvent{tick=%d, context=%s, id=%s}",
                tickNumber,
                gameContext.getClass().getSimpleName(),
                getEventId().toString().substring(0, 8));
    }
}
