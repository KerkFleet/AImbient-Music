package com.kerkfleet.aimbientmusic.state;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Implementation of context state management for the music system.
 * 
 * This class manages the storage and history of game contexts, providing
 * access to previous contexts for comparison and similarity matching.
 * It implements the context reset behavior required by Algorithm.md:76.
 * 
 * Thread Safety:
 * This class is thread-safe using synchronized blocks to protect context
 * state during async pipeline execution.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ContextStateManager implements IContextStateManager {

    private static final Logger LOGGER = LogManager.getLogger(ContextStateManager.class);

    // Configuration manager for accessing settings
    private final IConfigurationManager configManager;

    // Context state (thread-safe access via synchronization)
    private volatile IGameContext previousContext;
    private final LinkedList<IGameContext> contextHistory;

    /**
     * Creates a new ContextStateManager.
     * 
     * @param configManager configuration manager for accessing settings
     */
    public ContextStateManager(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.previousContext = null;
        this.contextHistory = new LinkedList<>();

        LOGGER.info("ContextStateManager initialized with max history size: {}", getMaxHistorySize());
    }

    @Override
    public IGameContext getPreviousContext() {
        return previousContext;
    }

    @Override
    public synchronized void updateContext(IGameContext newContext) {
        Objects.requireNonNull(newContext, "newContext cannot be null");

        LOGGER.debug("Updating context state - Previous hash: {}, New hash: {}",
                previousContext != null ? previousContext.getContextHash() : "none",
                newContext.getContextHash());

        // Store as previous context
        previousContext = newContext;

        // Add to history
        contextHistory.addFirst(newContext);

        // Maintain bounded history
        int maxSize = getMaxHistorySize();
        while (contextHistory.size() > maxSize) {
            IGameContext removed = contextHistory.removeLast();
            LOGGER.trace("Removed old context from history: {}", removed.getContextHash());
        }

        LOGGER.debug("Context history size: {}/{}", contextHistory.size(), maxSize);
    }

    @Override
    public synchronized void resetContext() {
        LOGGER.debug("Resetting context state per Algorithm.md:76");

        // Per algorithm: "old context being reset to the current context"
        // This means we keep the current context as the baseline for future comparisons
        // but clear any intermediate comparison state

        // The previous context stays as-is (becomes baseline for future triggers)
        // History is preserved for similarity matching

        LOGGER.debug("Context reset complete - Previous context: {}",
                previousContext != null ? previousContext.getContextHash() : "none");
    }

    @Override
    public synchronized Optional<IGameContext> getContextAtIndex(int historyIndex) {
        if (historyIndex < 0) {
            LOGGER.warn("Invalid history index: {} (must be >= 0)", historyIndex);
            return Optional.empty();
        }

        if (historyIndex >= contextHistory.size()) {
            LOGGER.trace("History index {} out of range (size: {})", historyIndex, contextHistory.size());
            return Optional.empty();
        }

        return Optional.of(contextHistory.get(historyIndex));
    }

    @Override
    public synchronized List<IGameContext> getRecentContexts(int count) {
        if (count <= 0) {
            LOGGER.warn("Invalid count for recent contexts: {} (must be > 0)", count);
            return Collections.emptyList();
        }

        int actualCount = Math.min(count, contextHistory.size());
        List<IGameContext> recentContexts = new ArrayList<>(actualCount);

        for (int i = 0; i < actualCount; i++) {
            recentContexts.add(contextHistory.get(i));
        }

        LOGGER.debug("Retrieved {} recent contexts (requested: {})", recentContexts.size(), count);
        return Collections.unmodifiableList(recentContexts);
    }

    @Override
    public synchronized int getHistorySize() {
        return contextHistory.size();
    }

    @Override
    public int getMaxHistorySize() {
        try {
            Integer configuredSize = configManager.getConfig(
                    MusicConfigDefaults.StateManagement.CONTEXT_HISTORY_SIZE);
            if (configuredSize == null) {
                configuredSize = MusicConfigDefaults.StateManagement.CONTEXT_HISTORY_SIZE.getDefaultValue();
            }
            if (configuredSize != null && configuredSize > 0) {
                return configuredSize;
            }
        } catch (Exception e) {
            LOGGER.warn("Error reading context history size from config: {}", e.getMessage());
        }

        Integer fallback = MusicConfigDefaults.StateManagement.CONTEXT_HISTORY_SIZE.getDefaultValue();
        return fallback != null && fallback > 0 ? fallback : 10;
    }

    @Override
    public synchronized void clearHistory() {
        LOGGER.info("Clearing all context history");

        int sizeBefore = contextHistory.size();
        contextHistory.clear();
        previousContext = null;

        LOGGER.info("Context history cleared - removed {} contexts", sizeBefore);
    }

    @Override
    public boolean hasContext() {
        return previousContext != null;
    }

    @Override
    public String toString() {
        return String.format("ContextStateManager{historySize=%d/%d, hasPrevious=%b}",
                getHistorySize(), getMaxHistorySize(), hasContext());
    }
}
