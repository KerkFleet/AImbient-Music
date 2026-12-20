package com.kerkfleet.aimbientmusic.processing.pipeline;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.state.IMusicStateManager;

/**
 * Context object passed between pipeline stages containing shared state and
 * services.
 * 
 * PipelineContext provides stages with access to:
 * - Event bus for publishing events
 * - Configuration manager for accessing settings
 * - Current game context
 * - State machine for state queries
 * - Shared data storage for inter-stage communication
 * 
 * This class is thread-safe and designed to be passed through the entire
 * pipeline execution without modification of core services.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class PipelineContext {

    // Core services (immutable)
    private final IMusicEventBus eventBus;
    private final IConfigurationManager configManager;
    private final IGameContext gameContext;

    // Execution context (immutable)
    private final String executionId;
    private final long startTime;

    // Shared data storage (thread-safe, mutable)
    private final Map<String, Object> sharedData;

    // State machine reference (for read-only queries)
    private volatile IMusicStateManager stateMachine;

    /**
     * Creates a new PipelineContext with the required services.
     * 
     * @param eventBus      event bus for publishing events
     * @param configManager configuration manager for accessing settings
     * @param gameContext   current game context being processed
     * @param executionId   unique identifier for this pipeline execution
     */
    public PipelineContext(
            IMusicEventBus eventBus,
            IConfigurationManager configManager,
            IGameContext gameContext,
            String executionId) {

        this.eventBus = Objects.requireNonNull(eventBus, "eventBus cannot be null");
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.gameContext = Objects.requireNonNull(gameContext, "gameContext cannot be null");
        this.executionId = Objects.requireNonNull(executionId, "executionId cannot be null");
        this.startTime = System.currentTimeMillis();
        this.sharedData = new ConcurrentHashMap<>();
    }

    /**
     * Gets the event bus for publishing events.
     * 
     * Stages should use this to publish events when significant processing
     * occurs, such as trigger detection, state transitions, or errors.
     * 
     * @return the event bus instance
     */
    public IMusicEventBus getEventBus() {
        return eventBus;
    }

    /**
     * Gets the configuration manager for accessing settings.
     * 
     * Stages should use this to access their configuration values
     * rather than hardcoding behavior.
     * 
     * @return the configuration manager instance
     */
    public IConfigurationManager getConfigManager() {
        return configManager;
    }

    /**
     * Gets the current game context being processed.
     * 
     * This contains all the contextual information about the current
     * game state that triggered this pipeline execution.
     * 
     * @return the current game context
     */
    public IGameContext getGameContext() {
        return gameContext;
    }

    /**
     * Gets the unique execution identifier for this pipeline run.
     * 
     * This can be used for logging, debugging, and correlating events
     * that belong to the same pipeline execution.
     * 
     * @return unique execution identifier
     */
    public String getExecutionId() {
        return executionId;
    }

    /**
     * Gets the start time of this pipeline execution.
     * 
     * @return start time in milliseconds since epoch
     */
    public long getStartTime() {
        return startTime;
    }

    /**
     * Gets the elapsed time since pipeline execution started.
     * 
     * @return elapsed time in milliseconds
     */
    public long getElapsedTime() {
        return System.currentTimeMillis() - startTime;
    }

    /**
     * Stores data that can be shared between pipeline stages.
     * 
     * This allows stages to pass information to subsequent stages
     * without coupling them directly. Keys should be descriptive
     * and preferably use a namespace pattern.
     * 
     * Example keys:
     * - "trigger.detected.type"
     * - "cooldown.remaining.seconds"
     * - "probability.roll.result"
     * 
     * @param key   the key to store data under
     * @param value the data to store
     * @param <T>   the type of data being stored
     */
    public <T> void setSharedData(String key, T value) {
        Objects.requireNonNull(key, "key cannot be null");
        if (value != null) {
            sharedData.put(key, value);
        } else {
            sharedData.remove(key);
        }
    }

    /**
     * Retrieves shared data stored by previous stages.
     * 
     * @param key  the key to look up
     * @param type the expected type of the data
     * @param <T>  the type of data expected
     * @return the stored data, or null if not found or wrong type
     */
    @SuppressWarnings("unchecked")
    public <T> T getSharedData(String key, Class<T> type) {
        Objects.requireNonNull(key, "key cannot be null");
        Objects.requireNonNull(type, "type cannot be null");

        Object value = sharedData.get(key);
        if (value != null && type.isInstance(value)) {
            return (T) value;
        }
        return null;
    }

    /**
     * Checks if shared data exists for the given key.
     * 
     * @param key the key to check
     * @return true if data exists for the key, false otherwise
     */
    public boolean hasSharedData(String key) {
        return sharedData.containsKey(key);
    }

    /**
     * Removes shared data for the given key.
     * 
     * @param key the key to remove
     * @return the previous value, or null if no value was stored
     */
    public Object removeSharedData(String key) {
        return sharedData.remove(key);
    }

    /**
     * Gets a copy of all shared data keys.
     * 
     * This is useful for debugging and logging purposes.
     * 
     * @return set of all shared data keys
     */
    public java.util.Set<String> getSharedDataKeys() {
        return new java.util.HashSet<>(sharedData.keySet());
    }

    /**
     * Sets the state machine reference for read-only queries.
     * 
     * This is set by the pipeline orchestrator and allows stages
     * to query the current state without direct dependencies.
     * 
     * @param stateMachine the state machine instance
     */
    public void setStateMachine(IMusicStateManager stateMachine) {
        this.stateMachine = stateMachine;
    }

    /**
     * Gets the state machine for read-only queries.
     * 
     * Pipeline stages can use this to query current state and capabilities
     * without creating direct dependencies on the State Layer.
     * 
     * @return the state machine instance, or null if not set
     */
    public IMusicStateManager getStateMachine() {
        return stateMachine;
    }

    /**
     * Convenience method to check if the system can currently process triggers.
     * 
     * This delegates to the state machine to determine if triggers can be
     * processed in the current state, implementing the algorithm requirement
     * that triggers should not overlap (Algorithm.md:74).
     * 
     * @return true if triggers can be processed, false otherwise
     */
    public boolean canProcessTrigger() {
        return stateMachine != null && stateMachine.canProcessTrigger();
    }

    @Override
    public String toString() {
        return "PipelineContext{" +
                "executionId='" + executionId + '\'' +
                ", startTime=" + startTime +
                ", elapsedTime=" + getElapsedTime() + "ms" +
                ", sharedDataKeys=" + sharedData.keySet() +
                '}';
    }
}