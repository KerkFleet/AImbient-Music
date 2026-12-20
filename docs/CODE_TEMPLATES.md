# 🏗️ Code Templates for AImbient Music

> **FOR AI AGENTS**: Use these exact templates to ensure architectural compliance and consistency.

## 🎯 Foundation Layer Templates

### Event Class Template
```java
package com.kerkfleet.aimbientmusic.foundation.events;

import java.util.UUID;

/**
 * Event published when [DESCRIBE_TRIGGER_CONDITION].
 * 
 * This event is part of the Foundation Layer and enables loose coupling
 * between system components through the event-driven architecture.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class [EventName]Event extends MusicEvent {
    
    private final [DataType] [dataField];
    
    /**
     * Creates a new [EventName]Event.
     * 
     * @param [dataField] [describe the parameter]
     */
    public [EventName]Event([DataType] [dataField]) {
        super();
        this.[dataField] = [dataField];
    }
    
    /**
     * Gets the [describe what this returns].
     * 
     * @return [describe return value]
     */
    public [DataType] get[DataField]() {
        return [dataField];
    }
    
    @Override
    public String toString() {
        return "[EventName]Event{" +
               "[dataField]=" + [dataField] +
               ", timestamp=" + getTimestamp() +
               ", eventId=" + getEventId() +
               '}';
    }
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        [EventName]Event that = ([EventName]Event) obj;
        return Objects.equals([dataField], that.[dataField]) &&
               Objects.equals(getEventId(), that.getEventId());
    }
    
    @Override
    public int hashCode() {
        return Objects.hash([dataField], getEventId());
    }
}
```

### Event Handler Template
```java
package com.kerkfleet.aimbientmusic.[layer];

import com.kerkfleet.aimbientmusic.foundation.eventbus.EventHandler;
import com.kerkfleet.aimbientmusic.foundation.events.[EventName]Event;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Handles [EventName]Event for [PURPOSE].
 * 
 * This handler is part of the [LAYER] Layer and processes events
 * according to the [RESPONSIBILITY] responsibilities.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class [HandlerName] implements EventHandler<[EventName]Event> {
    
    private static final Logger LOGGER = LogManager.getLogger([HandlerName].class);
    
    // Dependencies (injected via constructor)
    private final [DependencyType] [dependencyName];
    
    /**
     * Creates a new [HandlerName].
     * 
     * @param [dependencyName] [describe dependency]
     */
    public [HandlerName]([DependencyType] [dependencyName]) {
        this.[dependencyName] = Objects.requireNonNull([dependencyName], "[dependencyName] cannot be null");
    }
    
    @Override
    public void handle([EventName]Event event) {
        LOGGER.debug("Handling {}: {}", event.getClass().getSimpleName(), event);
        
        try {
            // Validate event
            if (!canHandle(event)) {
                LOGGER.debug("Cannot handle event: {}", event);
                return;
            }
            
            // Main handling logic
            processEvent(event);
            
            LOGGER.debug("Successfully handled {}", event.getClass().getSimpleName());
            
        } catch (Exception e) {
            LOGGER.error("Error handling {}: {}", event.getClass().getSimpleName(), e.getMessage(), e);
            // Optionally publish error event
            // eventBus.publish(new ErrorEvent(e, event));
        }
    }
    
    private boolean canHandle([EventName]Event event) {
        // Add validation logic here
        return event != null && event.get[DataField]() != null;
    }
    
    private void processEvent([EventName]Event event) {
        // TODO: Implement event processing logic
        [DataType] data = event.get[DataField]();
        // Process the data...
    }
    
    @Override
    public Class<[EventName]Event> getEventType() {
        return [EventName]Event.class;
    }
}
```

## 🔄 Processing Layer Templates

### Pipeline Stage Template
```java
package com.kerkfleet.aimbientmusic.processing.stages;

import com.kerkfleet.aimbientmusic.processing.pipeline.*;
import com.kerkfleet.aimbientmusic.foundation.events.*;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Pipeline stage that [DESCRIBE_STAGE_PURPOSE].
 * 
 * This stage is part of the main algorithm pipeline and implements
 * [SPECIFIC_ALGORITHM_STEP] from the Algorithm.md specification.
 * 
 * Algorithm Mapping:
 * - Algorithm Line [X]: [DESCRIPTION]
 * - Purpose: [DETAILED_PURPOSE]
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class [StageName]Stage implements IPipelineStage<[InputType], [OutputType]> {
    
    private static final Logger LOGGER = LogManager.getLogger([StageName]Stage.class);
    
    // Strategy dependencies (injected)
    private final [StrategyType] [strategyName];
    
    /**
     * Creates a new [StageName]Stage.
     * 
     * @param [strategyName] [describe strategy purpose]
     */
    public [StageName]Stage([StrategyType] [strategyName]) {
        this.[strategyName] = Objects.requireNonNull([strategyName], "[strategyName] cannot be null");
    }
    
    @Override
    public PipelineResult<[OutputType]> process([InputType] input, PipelineContext context) {
        LOGGER.debug("Processing {} in {}", input, getStageName());
        
        try {
            // 1. Validate input
            if (!canProcess(input)) {
                String message = "Cannot process input: " + input;
                LOGGER.debug(message);
                return PipelineResult.stop(message);
            }
            
            // 2. Perform stage-specific processing
            [OutputType] result = performStageLogic(input, context);
            
            // 3. Publish relevant events (if needed)
            if (shouldPublishEvent(result)) {
                context.getEventBus().publish(new [RelevantEvent](result));
            }
            
            // 4. Log success and return result
            LOGGER.debug("Successfully processed {} in {}: {}", input, getStageName(), result);
            return PipelineResult.continueWith(result);
            
        } catch (Exception e) {
            LOGGER.error("Error in {}: {}", getStageName(), e.getMessage(), e);
            context.getEventBus().publish(new PipelineErrorEvent(getStageName(), e));
            return PipelineResult.error("Processing failed: " + e.getMessage());
        }
    }
    
    private [OutputType] performStageLogic([InputType] input, PipelineContext context) {
        // TODO: Implement stage-specific logic here
        // Use injected strategies for algorithmic decisions
        
        // Example strategy usage:
        // if ([strategyName].shouldProceed(input)) {
        //     return [strategyName].process(input);
        // }
        
        throw new UnsupportedOperationException("Stage logic not yet implemented");
    }
    
    private boolean shouldPublishEvent([OutputType] result) {
        // Determine if this result should trigger an event
        return result != null; // Customize based on stage needs
    }
    
    @Override
    public String getStageName() {
        return "[StageName]Stage";
    }
    
    @Override
    public boolean canProcess([InputType] input) {
        return input != null; // Add more specific validation as needed
    }
}
```

## 🎯 Strategy Layer Templates

### Strategy Interface Template
```java
package com.kerkfleet.aimbientmusic.strategy.[category];

/**
 * Strategy interface for [STRATEGY_PURPOSE].
 * 
 * This strategy is part of the Strategy Layer and provides pluggable
 * algorithms for [SPECIFIC_BEHAVIOR]. Implementations can be swapped
 * via configuration without code changes.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface I[StrategyName]Strategy {
    
    /**
     * [DESCRIBE_MAIN_METHOD_PURPOSE].
     * 
     * @param [param1] [describe parameter]
     * @param [param2] [describe parameter]
     * @return [describe return value]
     * @throws [ExceptionType] if [describe exception condition]
     */
    [ReturnType] [mainMethod]([ParamType1] [param1], [ParamType2] [param2]);
    
    /**
     * Gets the configuration required for this strategy.
     * 
     * @return strategy configuration metadata
     */
    default StrategyConfiguration getConfiguration() {
        return StrategyConfiguration.builder()
            .withName(getClass().getSimpleName())
            .withDescription("[STRATEGY_DESCRIPTION]")
            .build();
    }
    
    /**
     * Validates whether this strategy can handle the given input.
     * 
     * @param [param] input to validate
     * @return true if strategy can handle input, false otherwise
     */
    default boolean canHandle([ParamType1] [param]) {
        return [param] != null;
    }
    
    /**
     * Gets the display name for this strategy (for UI/logging).
     * 
     * @return human-readable strategy name
     */
    default String getDisplayName() {
        return getClass().getSimpleName().replace("Strategy", "");
    }
}
```

### Strategy Implementation Template
```java
package com.kerkfleet.aimbientmusic.strategy.[category];

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * [STRATEGY_TYPE] implementation of [INTERFACE_NAME].
 * 
 * This strategy implements [ALGORITHM_DESCRIPTION] and provides
 * [SPECIFIC_BEHAVIOR] according to [CONFIGURATION_SECTION].
 * 
 * Configuration:
 * - [config.path.1]: [description]
 * - [config.path.2]: [description]
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class [ImplementationName]Strategy implements I[StrategyName]Strategy {
    
    private static final Logger LOGGER = LogManager.getLogger([ImplementationName]Strategy.class);
    
    // Configuration paths
    private static final ConfigPath<[Type]> [CONFIG_CONSTANT] = 
        ConfigPath.of("strategies.[category].[setting]", [Type].class);
    
    // Dependencies
    private final IConfigurationManager configManager;
    
    /**
     * Creates a new [ImplementationName]Strategy.
     * 
     * @param configManager configuration manager for accessing settings
     */
    public [ImplementationName]Strategy(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
    }
    
    @Override
    public [ReturnType] [mainMethod]([ParamType1] [param1], [ParamType2] [param2]) {
        LOGGER.debug("Executing {} strategy with params: {}, {}", getDisplayName(), [param1], [param2]);
        
        try {
            // 1. Validate inputs
            validateInputs([param1], [param2]);
            
            // 2. Get configuration
            [ConfigType] config = configManager.getConfig([CONFIG_CONSTANT]);
            
            // 3. Execute strategy logic
            [ReturnType] result = executeStrategyLogic([param1], [param2], config);
            
            // 4. Log and return result
            LOGGER.debug("Strategy {} completed with result: {}", getDisplayName(), result);
            return result;
            
        } catch (Exception e) {
            LOGGER.error("Error in strategy {}: {}", getDisplayName(), e.getMessage(), e);
            throw new StrategyException("Strategy execution failed", e);
        }
    }
    
    private void validateInputs([ParamType1] [param1], [ParamType2] [param2]) {
        if (!canHandle([param1])) {
            throw new IllegalArgumentException("Cannot handle param1: " + [param1]);
        }
        // Add more validation as needed
    }
    
    private [ReturnType] executeStrategyLogic([ParamType1] [param1], [ParamType2] [param2], [ConfigType] config) {
        // TODO: Implement strategy-specific algorithm here
        
        // Example configuration usage:
        // if (config.get[Setting]() > threshold) {
        //     return handleHighValue([param1], [param2]);
        // } else {
        //     return handleLowValue([param1], [param2]);
        // }
        
        throw new UnsupportedOperationException("Strategy logic not yet implemented");
    }
    
    @Override
    public StrategyConfiguration getConfiguration() {
        return StrategyConfiguration.builder()
            .withName(getDisplayName())
            .withDescription("[DETAILED_STRATEGY_DESCRIPTION]")
            .withConfigurationPath("[strategies.category.section]")
            .withRequiredSettings(
                "[setting1]", "[setting2]"  // List required config keys
            )
            .build();
    }
}
```

## 🏛️ State Layer Templates

### State Machine Event Handler Template
```java
package com.kerkfleet.aimbientmusic.state;

import com.kerkfleet.aimbientmusic.foundation.eventbus.EventHandler;
import com.kerkfleet.aimbientmusic.foundation.events.*;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * State machine component that handles [EVENT_TYPE] events and manages
 * state transitions according to the hierarchical state model.
 * 
 * This handler is responsible for [SPECIFIC_RESPONSIBILITY] and ensures
 * that state transitions follow the defined state machine rules.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class [StateMachineName] implements EventHandler<[EventType]> {
    
    private static final Logger LOGGER = LogManager.getLogger([StateMachineName].class);
    
    // State machine dependencies
    private final IMusicEventBus eventBus;
    private final StateTransitionValidator validator;
    
    // Current state
    private volatile MusicState currentState = MusicState.IDLE.MONITORING;
    
    /**
     * Creates a new [StateMachineName].
     * 
     * @param eventBus event bus for publishing state transitions
     * @param validator validator for state transition rules
     */
    public [StateMachineName](IMusicEventBus eventBus, StateTransitionValidator validator) {
        this.eventBus = Objects.requireNonNull(eventBus, "eventBus cannot be null");
        this.validator = Objects.requireNonNull(validator, "validator cannot be null");
    }
    
    @Override
    public void handle([EventType] event) {
        LOGGER.debug("State machine handling {}: {}", event.getClass().getSimpleName(), event);
        
        try {
            // Determine target state based on event
            MusicState targetState = determineTargetState(event);
            
            if (targetState != null && !targetState.equals(currentState)) {
                transitionTo(targetState, "Event: " + event.getClass().getSimpleName());
            }
            
        } catch (Exception e) {
            LOGGER.error("Error in state machine handling {}: {}", event.getClass().getSimpleName(), e.getMessage(), e);
        }
    }
    
    private MusicState determineTargetState([EventType] event) {
        // TODO: Implement state transition logic based on event type
        
        // Example logic:
        // if (event instanceof TriggerDetectedEvent) {
        //     return MusicState.ACTIVE.EVALUATING.CHECKING_COOLDOWN;
        // } else if (event instanceof TrackPlaybackEvent) {
        //     TrackPlaybackEvent playback = (TrackPlaybackEvent) event;
        //     if (playback.getAction() == PlaybackAction.START) {
        //         return MusicState.ACTIVE.PLAYING.AUDIO_ACTIVE;
        //     }
        // }
        
        return null; // No state change needed
    }
    
    /**
     * Transitions to the specified state if the transition is valid.
     * 
     * @param newState target state
     * @param reason reason for transition (for logging)
     * @return true if transition was successful, false otherwise
     */
    public boolean transitionTo(MusicState newState, String reason) {
        synchronized (this) {
            // Validate transition
            if (!validator.isTransitionAllowed(currentState, newState)) {
                LOGGER.warn("Invalid state transition from {} to {}: {}", currentState, newState, reason);
                return false;
            }
            
            MusicState previousState = currentState;
            currentState = newState;
            
            // Log transition
            LOGGER.info("State transition: {} -> {} ({})", previousState, newState, reason);
            
            // Publish state transition event
            eventBus.publish(new StateTransitionEvent(previousState, newState, reason));
            
            return true;
        }
    }
    
    /**
     * Gets the current state of the music system.
     * 
     * @return current state
     */
    public MusicState getCurrentState() {
        return currentState;
    }
    
    /**
     * Checks if the system can currently process new triggers.
     * 
     * @return true if triggers can be processed, false otherwise
     */
    public boolean canProcessTrigger() {
        return currentState.isIn(MusicState.IDLE) || 
               (currentState.isIn(MusicState.ACTIVE.EVALUATING) && hasPreemptiveTrigger());
    }
    
    private boolean hasPreemptiveTrigger() {
        // TODO: Implement preemptive trigger detection logic
        return false;
    }
    
    @Override
    public Class<[EventType]> getEventType() {
        return [EventType].class;
    }
}
```

## 📋 Configuration Layer Templates

### Configuration Manager Template
```java
package com.kerkfleet.aimbientmusic.configuration;

import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.ConfigurationChangedEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Configuration manager for [CONFIGURATION_SECTION].
 * 
 * This manager handles configuration loading, validation, and change
 * notification for the [SPECIFIC_DOMAIN] configuration section.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class [SectionName]ConfigurationManager implements IConfigurationManager {
    
    private static final Logger LOGGER = LogManager.getLogger([SectionName]ConfigurationManager.class);
    
    // Dependencies
    private final ConfigurationSource configSource;
    private final IMusicEventBus eventBus;
    private final ConfigurationValidator validator;
    
    // Configuration cache
    private final Map<String, Object> configCache = new ConcurrentHashMap<>();
    
    /**
     * Creates a new [SectionName]ConfigurationManager.
     * 
     * @param configSource source for configuration data
     * @param eventBus event bus for change notifications
     * @param validator validator for configuration values
     */
    public [SectionName]ConfigurationManager(
            ConfigurationSource configSource,
            IMusicEventBus eventBus,
            ConfigurationValidator validator) {
        this.configSource = Objects.requireNonNull(configSource, "configSource cannot be null");
        this.eventBus = Objects.requireNonNull(eventBus, "eventBus cannot be null");
        this.validator = Objects.requireNonNull(validator, "validator cannot be null");
        
        // Load initial configuration
        loadConfiguration();
    }
    
    @Override
    public <T> T getConfig(ConfigPath<T> path) {
        Objects.requireNonNull(path, "path cannot be null");
        
        try {
            // Check cache first
            Object cached = configCache.get(path.getPath());
            if (cached != null && path.getType().isInstance(cached)) {
                return path.getType().cast(cached);
            }
            
            // Load from source
            T value = configSource.getValue(path);
            
            // Validate
            if (!validator.isValid(path, value)) {
                T defaultValue = getDefaultValue(path);
                LOGGER.warn("Invalid configuration value for {}: {}. Using default: {}", 
                           path.getPath(), value, defaultValue);
                value = defaultValue;
            }
            
            // Cache and return
            configCache.put(path.getPath(), value);
            return value;
            
        } catch (Exception e) {
            LOGGER.error("Error getting configuration for {}: {}", path.getPath(), e.getMessage(), e);
            return getDefaultValue(path);
        }
    }
    
    @Override
    public <T> void updateConfig(ConfigPath<T> path, T value) {
        Objects.requireNonNull(path, "path cannot be null");
        
        try {
            // Validate new value
            if (!validator.isValid(path, value)) {
                throw new ConfigurationException("Invalid value for " + path.getPath() + ": " + value);
            }
            
            // Get old value for event
            T oldValue = getConfig(path);
            
            // Update source and cache
            configSource.setValue(path, value);
            configCache.put(path.getPath(), value);
            
            // Publish change event
            eventBus.publish(new ConfigurationChangedEvent(path.getPath(), oldValue, value));
            
            LOGGER.info("Configuration updated: {} = {} (was: {})", path.getPath(), value, oldValue);
            
        } catch (Exception e) {
            LOGGER.error("Error updating configuration for {}: {}", path.getPath(), e.getMessage(), e);
            throw new ConfigurationException("Failed to update configuration", e);
        }
    }
    
    private void loadConfiguration() {
        LOGGER.info("Loading configuration for {}", getClass().getSimpleName());
        
        try {
            // Pre-load critical configuration paths
            for (ConfigPath<?> path : getCriticalPaths()) {
                getConfig(path); // This will cache the value
            }
            
            LOGGER.info("Configuration loaded successfully");
            
        } catch (Exception e) {
            LOGGER.error("Error loading configuration: {}", e.getMessage(), e);
            throw new ConfigurationException("Failed to load configuration", e);
        }
    }
    
    private <T> T getDefaultValue(ConfigPath<T> path) {
        // TODO: Implement default value retrieval
        // This should load from default configuration file
        return configSource.getDefaultValue(path);
    }
    
    private List<ConfigPath<?>> getCriticalPaths() {
        // TODO: Return list of configuration paths that should be pre-loaded
        return List.of(
            // Example: ConfigPaths.ENABLED, ConfigPaths.VOLUME, etc.
        );
    }
}
```

## 🧪 Test Templates

### Unit Test Template
```java
package com.kerkfleet.aimbientmusic.[package];

import org.junit.jupiter.api.*;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for [ClassName].
 * 
 * Tests the [PURPOSE] functionality in isolation using mocks
 * for dependencies to ensure [SPECIFIC_BEHAVIOR].
 * 
 * @author KerkFleet
 */
class [ClassName]Test {
    
    // Test subject
    private [ClassName] [instanceName];
    
    // Mocked dependencies
    @Mock
    private [DependencyType] [dependencyName];
    
    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        [instanceName] = new [ClassName]([dependencyName]);
    }
    
    @AfterEach
    void tearDown() {
        // Clean up resources if needed
    }
    
    @Test
    @DisplayName("Should [expected_behavior] when [condition]")
    void should[ExpectedBehavior]When[Condition]() {
        // Arrange
        [InputType] input = create[InputType]();
        [OutputType] expectedOutput = create[OutputType]();
        when([dependencyName].[method](any())).thenReturn([mockResult]);
        
        // Act
        [OutputType] actualOutput = [instanceName].[methodUnderTest](input);
        
        // Assert
        assertEquals(expectedOutput, actualOutput);
        verify([dependencyName], times(1)).[method](input);
    }
    
    @Test
    @DisplayName("Should throw [ExceptionType] when [invalid_condition]")
    void shouldThrow[ExceptionType]When[InvalidCondition]() {
        // Arrange
        [InputType] invalidInput = create[InvalidInputType]();
        
        // Act & Assert
        assertThrows([ExceptionType].class, () -> {
            [instanceName].[methodUnderTest](invalidInput);
        });
        
        verifyNoInteractions([dependencyName]);
    }
    
    @Test
    @DisplayName("Should handle null input gracefully")
    void shouldHandleNullInputGracefully() {
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            [instanceName].[methodUnderTest](null);
        });
    }
    
    // Helper methods for creating test data
    private [InputType] create[InputType]() {
        // TODO: Create valid test input
        return new [InputType]([testData]);
    }
    
    private [OutputType] create[OutputType]() {
        // TODO: Create expected test output
        return new [OutputType]([testData]);
    }
    
    private [InputType] create[InvalidInputType]() {
        // TODO: Create invalid test input for error cases
        return new [InputType]([invalidTestData]);
    }
}
```

## 📝 Usage Instructions

### For AI Agents:
1. **Copy the appropriate template** for the component you're implementing
2. **Replace all placeholders** in `[brackets]` with actual values
3. **Fill in TODO sections** with real implementation logic
4. **Run architecture validation** to ensure compliance
5. **Add corresponding tests** using the test templates

### Template Customization:
- **Replace `[EventName]`** with actual event name (e.g., `TriggerDetected`)
- **Replace `[LayerName]`** with actual layer (Foundation, Processing, etc.)
- **Replace `[StrategyType]`** with strategy category (Debouncing, Probability, etc.)
- **Replace `[InputType]/[OutputType]`** with actual data types
- **Fill in all `TODO` comments** with real implementation

### Validation:
After using any template, run:
```bash
./gradlew checkArchitecture
./gradlew test
```

These templates ensure that every component follows the architectural patterns and maintains consistency across the entire system.
