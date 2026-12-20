<!-- e874b788-30a2-4445-8fb6-7ea13bfe8012 e7c0a24c-3790-43ed-85ba-e102987d0a27 -->
# State Layer Core Implementation Plan

## Overview

Abstract necessary state management from the debounce layer into a proper state layer, enabling multiple pipeline stages (Debounce, Trigger Detection, Track Selection) to access shared context state while maintaining proper architectural boundaries.

## Current Situation Analysis

### What Exists

- `MusicState.java` enum with hierarchical states (IDLE_MONITORING, ACTIVE_EVALUATING_*, ACTIVE_PROCESSING_*, ACTIVE_PLAYING_*)
- `DebounceFilterStage` stores `lastContext` as private field (line 62)
- `PipelineContext` has `stateMachine` placeholder (Object type, line 43)
- Algorithm requirement: Context reset after successful playback/errors

### Problem Statement

**Multiple pipeline stages need access to previous context:**

- **DebounceFilterStage** (Stage 2): Compares current vs previous to detect changes
- **TriggerDetectionStage** (Stage 3): Needs both contexts for `TriggerDetectedEvent`
- **TrackSelectionStage** (Stage 7): Needs context history for similarity matching
- **Algorithm**: "old context being reset to the current context before continuing" (Algorithm.md:76)

**Current architecture violation:**

Context state is embedded in `DebounceFilterStage` (Processing Layer) instead of abstracted to State Layer.

## Implementation Steps

### Step 1: Create State Layer Interfaces

**1.1 Create `IMusicStateManager` interface**

Location: `src/main/java/com/kerkfleet/aimbientmusic/state/IMusicStateManager.java`

Core responsibilities:

- Get/set current state
- Validate and execute state transitions
- Query state capabilities (canProcessTrigger, canStartMusic, etc.)
- Event-driven state change notifications

Methods:

```java
MusicState getCurrentState();
boolean transitionTo(MusicState newState, String reason);
boolean canTransition(MusicState from, MusicState to);
boolean canProcessTrigger();
boolean canStartMusic();
boolean isMusicPlaying();
```

**1.2 Create `IContextStateManager` interface**

Location: `src/main/java/com/kerkfleet/aimbientmusic/state/IContextStateManager.java`

Core responsibilities:

- Store and retrieve previous context
- Manage context history (for similarity matching)
- Handle context resets (per algorithm requirement)
- Provide context comparison access

Methods:

```java
IGameContext getPreviousContext();
void updateContext(IGameContext newContext);
void resetContext(); // Algorithm: reset after playback/error
Optional<IGameContext> getContextAtIndex(int historyIndex);
List<IGameContext> getRecentContexts(int count); // For track selection
void clearHistory();
```

### Step 2: Create State Transition Validation

**2.1 Create `StateTransitionValidator` class**

Location: `src/main/java/com/kerkfleet/aimbientmusic/state/StateTransitionValidator.java`

Validates state transitions based on hierarchical rules:

- IDLE → ACTIVE transitions (when trigger detected)
- ACTIVE substates progression (EVALUATING → PROCESSING → PLAYING)
- Error fallback states (any state → IDLE_COOLDOWN_WAITING)
- Preemption rules (combat can interrupt certain states)

Uses `MusicState.getNextState()` and `MusicState.getErrorFallbackState()` (lines 189-222 in MusicState.java)

### Step 3: Implement State Layer Components

**3.1 Create `ContextStateManager` implementation**

Location: `src/main/java/com/kerkfleet/aimbientmusic/state/ContextStateManager.java`

State storage:

- `previousContext`: IGameContext (last stable context)
- `contextHistory`: List<IGameContext> (configurable size, for track selection)
- Thread-safe access (volatile/concurrent collections)

Key features:

- Stores previous context (replaces `DebounceFilterStage.lastContext`)
- Maintains bounded history (configured via YAML: `state_management.context_history_size`)
- Implements reset logic per Algorithm.md:76
- Thread-safe for async pipeline execution

**3.2 Create `MusicStateManager` implementation**

Location: `src/main/java/com/kerkfleet/aimbientmusic/state/MusicStateManager.java`

Dependencies:

- `IMusicEventBus` (publish `StateTransitionEvent`)
- `StateTransitionValidator` (validate transitions)
- `IConfigurationManager` (state machine config)

Key features:

- Manages current `MusicState`
- Event-driven state changes (publishes `StateTransitionEvent`)
- Integration with `PipelineContext.stateMachine`
- Query methods for pipeline stages

### Step 4: Create State Layer Event Handlers

**4.1 Create `PipelineCompletionHandler`**

Location: `src/main/java/com/kerkfleet/aimbientmusic/state/PipelineCompletionHandler.java`

Listens to: `PipelineExecutionCompletedEvent`, `PipelineErrorEvent`

Responsibilities:

- Reset context after successful pipeline completion (Algorithm.md:76)
- Transition to appropriate state (IDLE_COOLDOWN_WAITING after success)
- Handle error states (transition to error fallback state)

**4.2 Create `TriggerDetectedStateHandler`**

Location: `src/main/java/com/kerkfleet/aimbientmusic/state/TriggerDetectedStateHandler.java`

Listens to: `TriggerDetectedEvent`

Responsibilities:

- Transition from IDLE_MONITORING → ACTIVE_EVALUATING_CHECKING_COOLDOWN
- Prevent overlapping trigger processing (Algorithm.md:74)

### Step 5: Refactor DebounceFilterStage

**Remove private context storage:**

```java
// BEFORE (DebounceFilterStage.java:62)
private IGameContext lastContext;

// AFTER
// Remove field, use contextStateManager instead
```

**Inject IContextStateManager:**

```java
private final IContextStateManager contextStateManager;

public DebounceFilterStage(
    IContextComparator contextComparator, 
    DebounceStrategyManager strategyManager,
    IContextStateManager contextStateManager) {
    // ...
}
```

**Update process() method:**

```java
// Get previous context from state layer
IGameContext lastContext = contextStateManager.getPreviousContext();

// After debouncing passes, update context in state layer
contextStateManager.updateContext(input);
```

### Step 6: Update PipelineContext Integration

**Type the state machine reference:**

```java
// PipelineContext.java:43
// BEFORE
private volatile Object stateMachine;

// AFTER  
private volatile IMusicStateManager stateMachine;
```

**Update convenience methods:**

```java
// PipelineContext.java:241-245
public boolean canProcessTrigger() {
    return stateMachine != null && stateMachine.canProcessTrigger();
}
```

### Step 7: Add State Layer Configuration

**Add to `music-config-defaults.yml`:**

```yaml
state_management:
  # Context history
  context_history_size: 10  # For track selection similarity
  
  # State transition settings
  allow_preemption: true  # Combat can interrupt
  preemptive_triggers:
    - BOSS_COMBAT
    - NORMAL_COMBAT
  
  # Context reset behavior
  reset_on_success: true    # Algorithm requirement
  reset_on_error: true      # Algorithm requirement
```

**Add to `MusicConfigDefaults.java`:**

Constants for state management config paths.

### Step 8: Update MusicSystemManager

**Initialize state layer components:**

```java
// Create context state manager
IContextStateManager contextStateManager = new ContextStateManager(configManager);

// Create state validator
StateTransitionValidator stateValidator = new StateTransitionValidator();

// Create music state manager
IMusicStateManager stateManager = new MusicStateManager(
    eventBus, stateValidator, configManager);

// Set in pipeline context
pipelineContext.setStateMachine(stateManager);

// Register state event handlers
eventBus.subscribe(PipelineExecutionCompletedEvent.class, 
    new PipelineCompletionHandler(stateManager, contextStateManager, eventBus));
eventBus.subscribe(TriggerDetectedEvent.class,
    new TriggerDetectedStateHandler(stateManager, eventBus));
```

**Update stage creation:**

```java
// Pass contextStateManager to DebounceFilterStage
IPipelineStage<IGameContext, IGameContext> debounceStage = 
    new DebounceFilterStage(contextComparator, debounceManager, contextStateManager);
```

### Step 9: Testing & Validation

**Create comprehensive tests:**

- `ContextStateManagerTest` - Context storage and history
- `MusicStateManagerTest` - State transitions and queries
- `StateTransitionValidatorTest` - Transition validation rules
- Integration tests for context reset behavior

**Verify architecture compliance:**

```bash
./gradlew checkArchitecture
./gradlew checkStateLayer
```

## Architecture Compliance

### Layer Boundaries

- ✅ **State Layer**: Manages state and context (no business logic)
- ✅ **Processing Layer**: Uses state layer via interfaces (no direct state storage)
- ✅ **Event-Driven**: All communication via events
- ✅ **Configuration-Driven**: State behavior configurable

### Events Flow

```
ContextTickEvent → Pipeline Stage 1 (Validate)
  → Pipeline Stage 2 (Debounce - uses IContextStateManager)
  → Pipeline Stage 3 (Trigger Detection - uses IContextStateManager)
  → TriggerDetectedEvent
  → TriggerDetectedStateHandler (transitions state)
  → Continue pipeline...
  → PipelineExecutionCompletedEvent
  → PipelineCompletionHandler (resets context, transitions to cooldown)
```

## Key Benefits

1. **Proper Separation of Concerns**: Context state managed by State Layer, not embedded in pipeline stages
2. **Reusability**: Multiple stages access same context state without coupling
3. **Algorithm Compliance**: Implements context reset requirement (Algorithm.md:76)
4. **State Machine Ready**: Foundation for full state machine implementation needed by later stages
5. **Testability**: State management isolated and independently testable
6. **Thread Safety**: Centralized context management with proper synchronization

## Dependencies on Existing Code

- `MusicState.java` (lines 1-228) - Already implemented
- `TriggerDetectedEvent` (lines 23-30) - Requires `previousContext` parameter
- Algorithm requirement (Algorithm.md:76) - Context reset specification
- `PipelineContext` (line 43) - State machine placeholder ready for implementation

## Next Stage Enablement

This implementation enables:

- **Stage 3 (TriggerDetectionStage)**: Access to previous context for trigger detection
- **Stage 7 (TrackSelectionStage)**: Access to context history for similarity matching
- **Full Algorithm**: Context reset behavior per specification
- **State-based pipeline control**: Proper state machine integration for all stages

### To-dos

- [ ] Create IMusicStateManager and IContextStateManager interfaces defining state layer contracts
- [ ] Implement StateTransitionValidator for validating state machine transitions
- [ ] Implement ContextStateManager for previous context storage and history management
- [ ] Implement MusicStateManager for state machine management and transitions
- [ ] Create PipelineCompletionHandler and TriggerDetectedStateHandler for state-based event reactions
- [ ] Refactor DebounceFilterStage to use IContextStateManager instead of private lastContext field
- [ ] Update PipelineContext to properly type stateMachine as IMusicStateManager and implement convenience methods
- [ ] Add state management configuration section to YAML defaults and MusicConfigDefaults.java
- [ ] Update MusicSystemManager to initialize and wire state layer components
- [ ] Create comprehensive test suite for all state layer components