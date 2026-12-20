# 🤖 AI Implementation Guide for AImbient Music

> **FOR AI AGENTS**: This is your step-by-step implementation guide. Follow this EXACTLY to maintain consistency across sessions and different AI agents.

## 🚨 Critical Rules for AI Agents

### Before Starting ANY Implementation
1. **ALWAYS** read `docs/ARCHITECTURE.md` first
2. **ALWAYS** read `docs/Algorithm.md` to understand the algorithm
3. **NEVER** deviate from the 5-layer architecture
4. **ALWAYS** implement interfaces before implementations
5. **MUST** use event-driven communication between layers

### Session Continuity Rules
- Read the TODO list to understand current progress
- Check recent commits to see what was last implemented
- Validate existing code against architecture before adding new code
- Update TODOs as you complete tasks

---

## 📋 Implementation Checklist

### Phase 1: Foundation Layer Setup
```bash
# Check if foundation exists
[ ] IMusicEventBus interface exists
[ ] Core MusicEvent classes exist
[ ] EventHandler interface exists
[ ] Basic event publishing/subscribing works

# Implementation order (MUST follow this order):
1. Create IMusicEventBus interface
2. Create MusicEvent base class
3. Create specific event classes
4. Create EventHandler interface
5. Implement ForgeEventBusAdapter
6. Create basic infrastructure classes
```

### Phase 2: Domain Models
```bash
# Domain models (create these before any layer implementations)
[ ] IGameContext interface
[ ] ITrigger interface
[ ] IAudioTrack interface
[ ] TriggerType enum
[ ] BiomeCategory enum
[ ] MusicState enum
[ ] All exception classes
```

### Phase 3: Configuration Layer
```bash
# Configuration system
[ ] IConfigurationManager interface
[ ] ConfigPath class
[ ] ConfigurationSource interface
[ ] Default configuration YAML file
[ ] Configuration validation
```

### Phase 4: State Layer
```bash
# State management
[ ] MusicState enum with hierarchical states
[ ] HierarchicalMusicStateMachine class
[ ] StateTransitionValidator
[ ] State change event handling
```

### Phase 5: Strategy Layer
```bash
# Strategy interfaces (create ALL interfaces first)
[ ] IDebounceStrategy interface
[ ] IProbabilityStrategy interface
[ ] ITrackSelectionStrategy interface
[ ] ICooldownStrategy interface
[ ] ITriggerDetector interface

# Strategy implementations (implement one type at a time)
[ ] Debouncing strategies
[ ] Probability strategies
[ ] Track selection strategies
[ ] Cooldown strategies
[ ] Trigger detectors
```

### Phase 6: Processing Layer
```bash
# Pipeline infrastructure
[ ] IPipelineStage interface
[ ] PipelineResult class
[ ] PipelineContext class
[ ] MusicAlgorithmPipeline class

# Pipeline stages (implement in algorithm order)
[ ] ContextValidationStage
[ ] DebounceFilterStage
[ ] TriggerDetectionStage
[ ] StateValidationStage
[ ] CooldownCheckStage
[ ] ProbabilityRollStage
[ ] TrackSelectionStage
[ ] AudioProcessingStage
```

### Phase 7: Minecraft Integration
```bash
# Client-side implementations
[ ] MinecraftContextGatherer
[ ] MinecraftAudioManager
[ ] ClientEventHandlers
[ ] Configuration GUI
```

---

## 🏗️ Implementation Templates

### Template: Event Class
```java
package com.kerkfleet.aimbientmusic.foundation.events;

/**
 * Event published when [DESCRIBE WHEN THIS HAPPENS].
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class [EventName]Event extends MusicEvent {
    private final [FieldType] [fieldName];
    
    public [EventName]Event([FieldType] [fieldName]) {
        this.[fieldName] = [fieldName];
    }
    
    public [FieldType] get[FieldName]() {
        return [fieldName];
    }
    
    @Override
    public String toString() {
        return "[EventName]Event{[fieldName]=" + [fieldName] + "}";
    }
}
```

### Template: Strategy Interface
```java
package com.kerkfleet.aimbientmusic.strategy.[category];

/**
 * Strategy for [DESCRIBE PURPOSE].
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface I[StrategyName]Strategy {
    
    /**
     * [DESCRIBE WHAT THIS METHOD DOES].
     * 
     * @param [param] [describe parameter]
     * @return [describe return value]
     */
    [ReturnType] [methodName]([ParamType] [param]);
    
    /**
     * Gets the configuration needed for this strategy.
     * 
     * @return strategy configuration
     */
    default StrategyConfiguration getConfiguration() {
        return StrategyConfiguration.empty();
    }
}
```

### Template: Pipeline Stage
```java
package com.kerkfleet.aimbientmusic.processing.stages;

import com.kerkfleet.aimbientmusic.foundation.events.*;
import com.kerkfleet.aimbientmusic.processing.pipeline.*;

/**
 * Pipeline stage that [DESCRIBE PURPOSE].
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class [StageName]Stage implements IPipelineStage<[InputType], [OutputType]> {
    
    private static final Logger LOGGER = LogManager.getLogger([StageName]Stage.class);
    
    @Override
    public PipelineResult<[OutputType]> process([InputType] input, PipelineContext context) {
        try {
            // 1. Validate input
            if (!canProcess(input)) {
                return PipelineResult.stop("Cannot process input: " + input);
            }
            
            // 2. Perform main logic
            [OutputType] result = performProcessing(input, context);
            
            // 3. Publish relevant events
            context.getEventBus().publish(new [RelevantEvent](result));
            
            // 4. Return result
            return PipelineResult.continueWith(result);
            
        } catch (Exception e) {
            LOGGER.error("Error in {}: {}", getStageName(), e.getMessage(), e);
            context.getEventBus().publish(new PipelineErrorEvent(getStageName(), e));
            return PipelineResult.error("Processing failed: " + e.getMessage());
        }
    }
    
    private [OutputType] performProcessing([InputType] input, PipelineContext context) {
        // TODO: Implement main logic here
        throw new UnsupportedOperationException("Not yet implemented");
    }
    
    @Override
    public String getStageName() {
        return "[StageName]Stage";
    }
    
    @Override
    public boolean canProcess([InputType] input) {
        return input != null;
    }
}
```

### Template: Event Handler
```java
package com.kerkfleet.aimbientmusic.[layer];

import com.kerkfleet.aimbientmusic.foundation.eventbus.EventHandler;
import com.kerkfleet.aimbientmusic.foundation.events.*;

/**
 * Handles [EVENT_TYPE] events for [PURPOSE].
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class [HandlerName] implements EventHandler<[EventType]> {
    
    private static final Logger LOGGER = LogManager.getLogger([HandlerName].class);
    
    @Override
    public void handle([EventType] event) {
        LOGGER.debug("Handling {}: {}", event.getClass().getSimpleName(), event);
        
        try {
            // TODO: Implement event handling logic
            
        } catch (Exception e) {
            LOGGER.error("Error handling {}: {}", event.getClass().getSimpleName(), e.getMessage(), e);
            // Optionally publish error event
        }
    }
    
    @Override
    public Class<[EventType]> getEventType() {
        return [EventType].class;
    }
}
```

---

## 🔄 Algorithm Implementation Mapping

### Algorithm Step → Pipeline Stage Mapping
```
Algorithm.md Line | Pipeline Stage | Purpose
------------------|----------------|--------
1: Gather Context | ContextValidationStage | Validates gathered context
2-3: Check Triggering Change | TriggerDetectionStage | Detects if change triggers music
4-5: Check Cooldown | CooldownCheckStage | Handles cooldown and preemption
6-8: Probability Roll | ProbabilityRollStage | Rolls for music playback
9-32: Track Selection | TrackSelectionStage | Chooses new vs existing track
Play & Reset | AudioProcessingStage | Plays track and resets context
```

### Context Properties Mapping
```
Algorithm.md Context | IGameContext Method | Implementation Location
---------------------|--------------------|-----------------------
Biome | getBiomeCategory() | MinecraftContextGatherer
Weather | getWeather() | MinecraftContextGatherer  
Time of day | getTimeOfDay() | MinecraftContextGatherer
Dimension | getDimension() | MinecraftContextGatherer
Underground? | isUnderground() | MinecraftContextGatherer
Activity | getCurrentActivity() | MinecraftContextGatherer
Height | getHeight() | MinecraftContextGatherer
Structure | getNearbyStructure() | MinecraftContextGatherer
Combat? | isInCombat() | MinecraftContextGatherer
Boss vicinity? | isNearBoss() | MinecraftContextGatherer
Health level | getHealthLevel() | MinecraftContextGatherer
Nearby mob count | getNearbyMobCount() | MinecraftContextGatherer
Light level | getLightLevel() | MinecraftContextGatherer
Equipment | getEquipment() | MinecraftContextGatherer
Mount? | isMounted() | MinecraftContextGatherer
```

---

## 🧪 Testing Requirements

### Required Test Files for Each Component
```java
// For every interface
[InterfaceName]Test.java - Contract tests

// For every implementation
[ClassName]Test.java - Unit tests
[ClassName]IntegrationTest.java - Integration tests

// For every pipeline stage
[StageName]StageTest.java - Stage-specific tests

// For every event handler
[HandlerName]Test.java - Event handling tests
```

### Test Template
```java
package com.kerkfleet.aimbientmusic.[package];

import org.junit.jupiter.api.*;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Tests for [ClassName].
 * 
 * @author KerkFleet
 */
class [ClassName]Test {
    
    @Mock
    private [DependencyType] [dependencyName];
    
    private [ClassName] [instanceName];
    
    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        [instanceName] = new [ClassName]([dependencies]);
    }
    
    @Test
    @DisplayName("Should [describe expected behavior]")
    void should[ExpectedBehavior]() {
        // Arrange
        [InputType] input = create[InputType]();
        [OutputType] expected = create[OutputType]();
        
        // Act
        [OutputType] actual = [instanceName].[methodName](input);
        
        // Assert
        assertEquals(expected, actual);
    }
    
    // TODO: Add more tests covering edge cases and error conditions
}
```

---

## 🔍 Validation Commands

### Architecture Compliance Check
```bash
# Run before committing any code
./gradlew checkArchitecture

# Check specific layer dependencies
./gradlew checkFoundationLayer
./gradlew checkProcessingLayer
./gradlew checkStateLayer
./gradlew checkStrategyLayer
./gradlew checkConfigurationLayer
```

### Event Flow Validation
```bash
# Verify events are properly published/consumed
./gradlew validateEventFlow

# Check for missing event handlers
./gradlew checkEventHandlers
```

---

## 🐛 Common Mistakes to Avoid

### ❌ Anti-Pattern: Direct Layer Dependencies
```java
// WRONG - Direct dependency between layers
public class TriggerDetectionStage {
    private final StateManager stateManager; // NO!
    
    public void process() {
        if (stateManager.canProcess()) { // NO!
            // ...
        }
    }
}
```

### ✅ Correct Pattern: Event-Driven Communication
```java
// CORRECT - Event-driven communication
public class TriggerDetectionStage {
    public PipelineResult process(IGameContext input, PipelineContext context) {
        // Check state via context, not direct dependency
        if (!context.getStateMachine().canProcessTrigger()) {
            return PipelineResult.stop("State machine not ready");
        }
        
        // Publish event for other layers to react
        ITrigger trigger = detectTrigger(input);
        context.getEventBus().publish(new TriggerDetectedEvent(trigger, input));
        
        return PipelineResult.continueWith(trigger);
    }
}
```

### ❌ Anti-Pattern: Hardcoded Values
```java
// WRONG - Hardcoded behavior
if (random.nextDouble() < 0.1) { // NO!
    playMusic();
}
```

### ✅ Correct Pattern: Strategy-Based
```java
// CORRECT - Strategy-based behavior
if (probabilityStrategy.rollForPlayback(trigger.getProbability())) {
    playMusic();
}
```

---

## 📝 Implementation Journal Template

Update this file: `docs/IMPLEMENTATION_LOG.md`

```markdown
# Implementation Progress Log

## Current Session: [DATE]
**AI Agent**: [Claude/ChatGPT/etc]
**Starting Point**: [What was completed when session started]
**Goal**: [What to accomplish this session]

### Completed This Session
- [ ] [Task 1]
- [ ] [Task 2]
- [ ] [Task 3]

### Issues Encountered
- [Issue 1]: [How resolved]
- [Issue 2]: [How resolved]

### Next Session Priority
1. [Next task]
2. [Next task]
3. [Next task]

### Architecture Compliance
- [ ] All new classes in correct packages
- [ ] Event-driven communication used
- [ ] No direct layer dependencies
- [ ] Tests added for new components
```

---

## 🎯 Quick Start for New AI Session

1. **Read Current State**:
   ```bash
   cat IMPLEMENTATION_LOG.md
   cat TODO.md  # If it exists
   git log --oneline -10  # Recent commits
   ```

2. **Validate Architecture**:
   ```bash
   ./gradlew checkArchitecture
   ```

3. **Check Current TODOs**:
   - Read existing TODO items
   - Update status of completed items
   - Add new TODOs for current session

4. **Continue Implementation**:
   - Follow the phase checklist above
   - Use provided templates
   - Maintain event-driven patterns
   - Update progress as you go

Remember: **Consistency is key**. Every AI agent MUST follow these patterns to ensure the codebase remains maintainable and the architecture stays intact across sessions.
