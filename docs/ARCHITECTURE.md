# 🏗️ AImbient Music Architecture Guide

> **CRITICAL**: This document is the AUTHORITATIVE architectural blueprint for AImbient Music. ALL AI agents and developers MUST follow this structure. No deviations without updating this document first.

## 🚨 AI Agent Instructions

### Mandatory Rules for AI Implementation
1. **ALWAYS** read this document before making architectural decisions
2. **NEVER** create classes outside the defined layer structure
3. **ALWAYS** use the provided interfaces and patterns
4. **MUST** follow the interaction patterns between layers
5. **REQUIRED** to implement proper event-driven communication
6. **FORBIDDEN** to create direct dependencies between layers (except Foundation Layer)

### Quick Architecture Validation Checklist
Before implementing ANY component:
- [ ] Which layer does this belong to?
- [ ] What events will it publish/consume?
- [ ] What configuration does it need?
- [ ] How does it fit the pipeline flow?
- [ ] Does it follow the state machine rules?

---

## 🏛️ 5-Layer Hybrid Architecture

```
┌─────────────────────────────────────────────────────┐
│                Configuration Layer                   │ ← Data-driven behavior
├─────────────────────────────────────────────────────┤
│                  Strategy Layer                     │ ← Pluggable algorithms
├─────────────────────────────────────────────────────┤
│                   State Layer                       │ ← State management
├─────────────────────────────────────────────────────┤
│                Processing Layer                     │ ← Algorithm pipeline
├─────────────────────────────────────────────────────┤
│                Foundation Layer                     │ ← Event infrastructure
└─────────────────────────────────────────────────────┘
```

---

## 📁 Package Structure (MANDATORY)

```
com.kerkfleet.aimbientmusic/
├── foundation/              # Foundation Layer
│   ├── events/
│   │   ├── MusicEvent.java
│   │   ├── ContextTickEvent.java
│   │   ├── TriggerDetectedEvent.java
│   │   ├── StateTransitionEvent.java
│   │   └── TrackPlaybackEvent.java
│   ├── eventbus/
│   │   ├── IMusicEventBus.java
│   │   ├── EventHandler.java
│   │   └── ForgeEventBusAdapter.java
│   └── infrastructure/
│       ├── ServerConnector.java
│       ├── FileManager.java
│       └── AudioEngine.java
│
├── processing/              # Processing Layer
│   ├── pipeline/
│   │   ├── IPipelineStage.java
│   │   ├── PipelineResult.java
│   │   ├── PipelineContext.java
│   │   └── MusicAlgorithmPipeline.java
│   ├── stages/
│   │   ├── ContextValidationStage.java
│   │   ├── DebounceFilterStage.java
│   │   ├── TriggerDetectionStage.java
│   │   ├── StateValidationStage.java
│   │   ├── CooldownCheckStage.java
│   │   ├── ProbabilityRollStage.java
│   │   ├── TrackSelectionStage.java
│   │   └── AudioProcessingStage.java
│   └── context/
│       ├── IGameContext.java
│       ├── IContextGatherer.java
│       ├── IContextComparator.java
│       └── ContextChangeDetector.java
│
├── state/                   # State Layer
│   ├── MusicState.java
│   ├── HierarchicalMusicStateMachine.java
│   ├── StateTransitionValidator.java
│   └── StateChangeListener.java
│
├── strategy/                # Strategy Layer
│   ├── debouncing/
│   │   ├── IDebounceStrategy.java
│   │   ├── TimeWindowDebounceStrategy.java
│   │   ├── ThresholdDebounceStrategy.java
│   │   ├── HysteresisDebounceStrategy.java
│   │   └── AdaptiveDebounceManager.java
│   ├── probability/
│   │   ├── IProbabilityStrategy.java
│   │   ├── AdaptiveProbabilityStrategy.java
│   │   └── ProbabilityContext.java
│   ├── selection/
│   │   ├── ITrackSelectionStrategy.java
│   │   ├── SimilarityBasedTrackSelector.java
│   │   └── TrackSelectionResult.java
│   ├── cooldown/
│   │   ├── ICooldownStrategy.java
│   │   ├── AdaptiveCooldownStrategy.java
│   │   └── CooldownFrequency.java
│   └── triggers/
│       ├── ITriggerDetector.java
│       ├── BiomeTriggerDetector.java
│       ├── CombatTriggerDetector.java
│       ├── HeightTriggerDetector.java
│       └── CompositeTriggerDetector.java
│
├── configuration/           # Configuration Layer
│   ├── IConfigurationManager.java
│   ├── ConfigurationSource.java
│   ├── ConfigPath.java
│   ├── ConfigurationSection.java
│   └── MusicConfigDefaults.java
│
├── domain/                  # Shared domain models
│   ├── models/
│   │   ├── IAudioTrack.java
│   │   ├── ITrigger.java
│   │   ├── BiomeCategory.java
│   │   ├── TriggerType.java
│   │   └── PlaybackAction.java
│   └── exceptions/
│       ├── MusicException.java
│       ├── AudioException.java
│       └── ConfigurationException.java
│
└── client/                  # Minecraft-specific integration
    ├── MinecraftContextGatherer.java
    ├── MinecraftAudioManager.java
    ├── ClientEventHandlers.java
    └── gui/
        └── ConfigScreen.java
```

---

## 🔄 Layer Interaction Rules

### Foundation Layer (Base of Everything)
**Purpose**: Event infrastructure and external integrations

**Rules**:
- ALL communication between layers MUST go through events
- NO layer can directly reference another layer's classes
- ALL external dependencies (Minecraft, HTTP, File I/O) live here
- Events are the ONLY allowed cross-layer communication

**Mandatory Interfaces**:
```java
public interface IMusicEventBus {
    void publish(MusicEvent event);
    <T extends MusicEvent> void subscribe(Class<T> eventType, EventHandler<T> handler);
    void unsubscribe(EventHandler<?> handler);
}

public abstract class MusicEvent {
    private final long timestamp = System.currentTimeMillis();
    private final UUID eventId = UUID.randomUUID();
    // Must be immutable
}
```

### Processing Layer (Algorithm Implementation)
**Purpose**: Implements the main algorithm as a pipeline

**Rules**:
- MUST implement the algorithm from Algorithm.md as pipeline stages
- Each stage MUST be independently testable
- MUST publish events at each major decision point
- Pipeline flow MUST match the algorithm exactly

**Mandatory Pipeline Stages** (in order):
1. `ContextValidationStage` - Validate gathered context
2. `DebounceFilterStage` - Apply debouncing rules
3. `TriggerDetectionStage` - Detect triggering changes
4. `StateValidationStage` - Check state machine allows processing
5. `CooldownCheckStage` - Check cooldown/preemption rules
6. `ProbabilityRollStage` - Roll for music playback
7. `TrackSelectionStage` - Choose new vs existing track
8. `AudioProcessingStage` - Generate/load and play

**Required Interface**:
```java
public interface IPipelineStage<TInput, TOutput> {
    PipelineResult<TOutput> process(TInput input, PipelineContext context);
    String getStageName();
    boolean canProcess(TInput input);
}
```

### State Layer (State Management)
**Purpose**: Manages complex state transitions and prevents conflicts

**Rules**:
- MUST use hierarchical states as defined
- MUST prevent invalid state transitions
- MUST publish StateTransitionEvent for all changes
- State machine MUST prevent overlapping operations

**Mandatory States**:
```java
public enum MusicState {
    IDLE {
        MONITORING,           // Watching for context changes
        COOLDOWN_WAITING     // In cooldown period
    },
    ACTIVE {
        EVALUATING {
            CHECKING_COOLDOWN,
            ROLLING_PROBABILITY,
            SELECTING_TRACK
        },
        PROCESSING {
            GENERATING_TRACK,    // Calling external API
            LOADING_TRACK,       // Loading from disk
            PREPARING_PLAYBACK   // Setting up audio
        },
        PLAYING {
            AUDIO_ACTIVE,        // Music currently playing
            TRANSITIONING        // Fading in/out
        }
    }
}
```

### Strategy Layer (Pluggable Algorithms)
**Purpose**: Implements specific behaviors as swappable strategies

**Rules**:
- ALL algorithmic decisions MUST be strategy-based
- Strategies MUST be configurable
- MUST support runtime strategy swapping
- Each strategy type MUST have a clear interface

**Mandatory Strategy Types**:
- `IDebounceStrategy` - For handling rapid context changes
- `IProbabilityStrategy` - For probability calculations
- `ITrackSelectionStrategy` - For choosing tracks
- `ICooldownStrategy` - For cooldown management
- `ITriggerDetector` - For detecting context triggers

### Configuration Layer (Data-Driven Behavior)
**Purpose**: Allows runtime modification without code changes

**Rules**:
- ALL behavior parameters MUST be configurable
- Configuration changes MUST publish events
- MUST support hot-reloading
- Configuration MUST validate on load

**Required Configuration Sections**:
- `algorithm` - Pipeline configuration
- `state_machine` - State transition rules
- `strategies` - Strategy selection and parameters
- `triggers` - Trigger probabilities and settings
- `audio` - Audio system settings
- `server` - External server configuration

---

## 🔄 Event Flow Patterns

### Standard Event Flow
```
1. ContextTickEvent (every second)
   ↓
2. Pipeline processes context
   ↓
3. TriggerDetectedEvent (if trigger found)
   ↓
4. StateTransitionEvent (state machine reacts)
   ↓
5. Additional pipeline stages
   ↓
6. TrackPlaybackEvent (if successful)
   ↓
7. StateTransitionEvent (to playing state)
```

### Error Handling Pattern
```
1. Any stage throws exception
   ↓
2. PipelineErrorEvent published
   ↓
3. ErrorRecoveryHandler reacts
   ↓
4. StateTransitionEvent (back to safe state)
   ↓
5. ContextResetEvent (algorithm restarts)
```

---

## 🧪 Implementation Validation

### Layer Dependency Check
```bash
# Run this to validate layer dependencies
./gradlew checkArchitecture
```

### Required Tests
Each layer MUST have:
- **Unit Tests**: Test components in isolation
- **Integration Tests**: Test layer interactions via events
- **Contract Tests**: Verify interface implementations

### Automated Validation
- **ArchUnit**: Validates package dependencies
- **Event Flow Tests**: Verify event publishing/consumption
- **State Machine Tests**: Validate state transitions
- **Pipeline Tests**: Test each stage independently

---

## 🚫 Anti-Patterns (FORBIDDEN)

### Direct Layer Communication
```java
// FORBIDDEN - Direct dependency
public class TriggerDetectionStage {
    private CooldownManager cooldownManager; // NO!
    
    public void process() {
        if (cooldownManager.isReady()) { // NO!
            // ...
        }
    }
}
```

### Bypassing Events
```java
// FORBIDDEN - Direct method calls between layers
stateMachine.transitionTo(PLAYING); // NO!

// CORRECT - Use events
eventBus.publish(new RequestStateTransitionEvent(PLAYING));
```

### Hardcoded Behavior
```java
// FORBIDDEN - Hardcoded values
if (random.nextDouble() < 0.1) { // NO!

// CORRECT - Configurable
if (probabilityStrategy.rollForPlayback(triggerProbability)) {
```

### Monolithic Classes
```java
// FORBIDDEN - Too many responsibilities
public class MusicManager {
    // 500+ lines doing everything // NO!
}

// CORRECT - Single responsibility per class
public class ContextGatherer { /* only gathers context */ }
public class TriggerDetector { /* only detects triggers */ }
```

---

## 🎯 Implementation Priority

### Phase 1: Foundation (MUST implement first)
1. Event system (`IMusicEventBus`, core events)
2. Basic configuration system
3. State machine framework

### Phase 2: Core Algorithm (MUST implement second)
1. Pipeline infrastructure
2. Context gathering and comparison
3. Trigger detection

### Phase 3: Strategies (MUST implement third)
1. Debouncing strategies
2. Probability strategies
3. Track selection strategies

### Phase 4: Integration (MUST implement last)
1. Minecraft-specific implementations
2. Audio system integration
3. GUI and configuration screens

---

## 📋 AI Implementation Checklist

When implementing ANY component, verify:

- [ ] **Layer Assignment**: Component is in correct package/layer
- [ ] **Interface Compliance**: Implements required interfaces
- [ ] **Event Integration**: Publishes/consumes appropriate events
- [ ] **Configuration Support**: Uses configuration system
- [ ] **State Awareness**: Respects state machine rules
- [ ] **Error Handling**: Proper exception handling and recovery
- [ ] **Testing**: Unit tests and integration tests included
- [ ] **Documentation**: JavaDoc with examples
- [ ] **Thread Safety**: Proper concurrency handling
- [ ] **Memory Management**: No memory leaks

---

## 🔧 Development Commands

```bash
# Validate architecture compliance
./gradlew checkArchitecture

# Run layer-specific tests
./gradlew testFoundationLayer
./gradlew testProcessingLayer
./gradlew testStateLayer
./gradlew testStrategyLayer
./gradlew testConfigurationLayer

# Generate architecture diagrams
./gradlew generateArchitectureDocs

# Validate event flow
./gradlew validateEventFlow
```

---

## 📚 Quick Reference

### Key Files to Always Check
- `docs/ARCHITECTURE.md` (this file) - Architecture rules
- `docs/Algorithm.md` - Algorithm specification
- `src/main/resources/music-config.yml` - Default configuration
- `architecture-tests/` - Architecture validation tests

### When in Doubt
1. Check this document first
2. Look at existing implementations in the same layer
3. Verify with architecture tests
4. Follow the event flow patterns

---

**Remember**: This architecture ensures maintainability, testability, and prevents the algorithm complexity from becoming unmanageable. NEVER compromise on these principles for short-term convenience.
