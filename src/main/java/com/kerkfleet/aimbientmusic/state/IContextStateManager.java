package com.kerkfleet.aimbientmusic.state;

import java.util.List;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Interface for managing game context state and history.
 * 
 * This interface provides the contract for context state management,
 * including storage of previous contexts, context history for similarity
 * matching, and context resets as required by the algorithm.
 * 
 * The context state manager is responsible for:
 * - Storing the previous context for comparison
 * - Maintaining a bounded history of contexts
 * - Implementing context reset logic per Algorithm.md:76
 * - Thread-safe access to context state
 * 
 * This abstraction allows multiple pipeline stages (Debounce, Trigger
 * Detection,
 * Track Selection) to access shared context state without direct coupling.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IContextStateManager {

    /**
     * Gets the previous context.
     * 
     * This is the last stable context that was processed and can be used
     * for comparison with the current context to detect changes.
     * 
     * @return the previous context, or null if no context has been stored yet
     */
    IGameContext getPreviousContext();

    /**
     * Updates the context state with a new current context.
     * 
     * This stores the new context as the previous context and adds it to
     * the history for similarity matching. The history is bounded by
     * configuration (state_management.context_history_size).
     * 
     * @param newContext the new current context to store
     */
    void updateContext(IGameContext newContext);

    /**
     * Resets the context state.
     * 
     * Per Algorithm.md:76, context should be reset after:
     * - Successful music playback
     * - Pipeline errors
     * - Triggers that reach probability roll
     * 
     * This sets the current context as the previous context and clears
     * any intermediate state to ensure future triggers are based on
     * changes from this point forward.
     */
    void resetContext();

    /**
     * Gets a context from the history at the specified index.
     * 
     * Index 0 is the most recent context, 1 is the previous one, etc.
     * This is useful for track selection similarity matching.
     * 
     * @param historyIndex the index in history (0 = most recent)
     * @return Optional containing the context if it exists
     */
    Optional<IGameContext> getContextAtIndex(int historyIndex);

    /**
     * Gets the most recent N contexts from history.
     * 
     * This is used by track selection stage for similarity matching
     * against previously played tracks.
     * 
     * @param count the number of recent contexts to retrieve
     * @return list of recent contexts (newest first), may be smaller than count
     */
    List<IGameContext> getRecentContexts(int count);

    /**
     * Gets the current size of the context history.
     * 
     * @return number of contexts currently stored in history
     */
    int getHistorySize();

    /**
     * Gets the maximum configured history size.
     * 
     * @return maximum number of contexts that can be stored
     */
    int getMaxHistorySize();

    /**
     * Clears all context history.
     * 
     * This removes all stored contexts including the previous context.
     * Should be used during system resets or when starting fresh.
     */
    void clearHistory();

    /**
     * Checks if any context has been stored yet.
     * 
     * @return true if at least one context has been stored
     */
    boolean hasContext();
}
