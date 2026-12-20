# 📁 AImbient Music Package Structure

> **FOR AI AGENTS**: This document shows the complete package structure and where to place new files during development.

## 🏗️ Complete Package Structure

```
com.kerkfleet.aimbientmusic/
├── 📦 foundation/              # 🏗️ FOUNDATION LAYER
│   ├── events/                 # All MusicEvent subclasses
│   ├── eventbus/               # Event system interfaces (IMusicEventBus, EventHandler)
│   └── infrastructure/         # External integrations (ServerConnector, AudioEngine)
│
├── 📦 processing/              # ⚙️ PROCESSING LAYER
│   ├── pipeline/               # Pipeline infrastructure (IPipelineStage, PipelineContext)
│   ├── stages/                 # 8 Algorithm stages (ContextValidationStage, etc.)
│   └── context/                # Context gathering (IGameContext, ContextGatherer)
│
├── 📦 state/                   # 🔄 STATE LAYER
│   # State machine and transitions (MusicState, StateMachine)
│
├── 📦 strategy/                # 🧩 STRATEGY LAYER
│   ├── debouncing/             # Debouncing strategies
│   ├── probability/            # Probability calculation strategies
│   ├── selection/              # Track selection strategies
│   ├── cooldown/               # Cooldown management strategies
│   └── triggers/               # Trigger detection strategies
│
├── 📦 configuration/           # ⚙️ CONFIGURATION LAYER
│   # YAML configuration system (IConfigurationManager, ConfigPath)
│
├── 📦 domain/                  # 🏛️ DOMAIN LAYER
│   ├── models/                 # Core interfaces (IAudioTrack, ITrigger)
│   └── exceptions/             # Domain exceptions (MusicException, etc.)
│
├── 📦 client/                  # 🎮 MINECRAFT INTEGRATION
│   ├── events/                 # ClientEvents.java (existing)
│   ├── audio/                  # Minecraft audio integration (empty)
│   └── gui/                    # Configuration screens (empty)
│
└── 📦 common/                  # 🔄 LEGACY (TO BE REFACTORED)
    ├── config/                 # ModConfig.java (Forge config - to be replaced)
    └── network/                # Network handling (empty)
```

## 🎯 Implementation Priority Order

### Phase 1: Foundation Layer (IMPLEMENT FIRST)
```
foundation/
├── events/MusicEvent.java
├── events/ContextTickEvent.java
├── events/TriggerDetectedEvent.java
├── events/StateTransitionEvent.java
├── events/TrackPlaybackEvent.java
├── eventbus/IMusicEventBus.java
├── eventbus/EventHandler.java
├── eventbus/ForgeEventBusAdapter.java
└── infrastructure/...
```

### Phase 2: Domain Models (IMPLEMENT SECOND)
```
domain/
├── models/IAudioTrack.java
├── models/ITrigger.java
├── models/BiomeCategory.java
├── models/TriggerType.java
├── models/PlaybackAction.java
├── exceptions/MusicException.java
├── exceptions/AudioException.java
└── exceptions/ConfigurationException.java
```

### Phase 3: Configuration Layer (IMPLEMENT THIRD)
```
configuration/
├── IConfigurationManager.java
├── ConfigurationSource.java
├── ConfigPath.java
├── ConfigurationSection.java
└── MusicConfigDefaults.java
```

### Phase 4: State Layer (IMPLEMENT FOURTH)
```
state/
├── MusicState.java
├── HierarchicalMusicStateMachine.java
├── StateTransitionValidator.java
└── StateChangeListener.java
```

### Phase 5: Processing Layer (IMPLEMENT FIFTH)
```
processing/
├── pipeline/IPipelineStage.java
├── pipeline/PipelineResult.java
├── pipeline/PipelineContext.java
├── pipeline/MusicAlgorithmPipeline.java
├── stages/ContextValidationStage.java
├── stages/DebounceFilterStage.java
├── stages/TriggerDetectionStage.java
├── stages/StateValidationStage.java
├── stages/CooldownCheckStage.java
├── stages/ProbabilityRollStage.java
├── stages/TrackSelectionStage.java
├── stages/AudioProcessingStage.java
├── context/IGameContext.java
├── context/IContextGatherer.java
├── context/IContextComparator.java
└── context/ContextChangeDetector.java
```

### Phase 6: Strategy Layer (IMPLEMENT SIXTH)
```
strategy/
├── debouncing/IDebounceStrategy.java
├── debouncing/TimeWindowDebounceStrategy.java
├── debouncing/ThresholdDebounceStrategy.java
├── debouncing/HysteresisDebounceStrategy.java
├── debouncing/AdaptiveDebounceManager.java
├── probability/IProbabilityStrategy.java
├── probability/AdaptiveProbabilityStrategy.java
├── probability/ProbabilityContext.java
├── selection/ITrackSelectionStrategy.java
├── selection/SimilarityBasedTrackSelector.java
├── selection/TrackSelectionResult.java
├── cooldown/ICooldownStrategy.java
├── cooldown/AdaptiveCooldownStrategy.java
├── cooldown/CooldownFrequency.java
├── triggers/ITriggerDetector.java
├── triggers/BiomeTriggerDetector.java
├── triggers/CombatTriggerDetector.java
├── triggers/HeightTriggerDetector.java
└── triggers/CompositeTriggerDetector.java
```

### Phase 7: Minecraft Integration (IMPLEMENT LAST)
```
client/
├── MinecraftContextGatherer.java
├── MinecraftAudioManager.java
├── ClientEventHandlers.java
└── gui/ConfigScreen.java
```

## ✅ Legacy Migration Complete

### `common/` Package
- **Status**: ✅ **REMOVED** - Legacy Forge configuration successfully migrated
- **Action**: ✅ **COMPLETED** - Now using new YAML Configuration Layer
- **Timeline**: ✅ **COMPLETED** - Migration completed

### `data/` Package
- **Status**: Empty, not part of architecture
- **Action**: Remove if not needed

## 📋 AI Agent Guidelines

### Where to Place New Files

1. **Events** → `foundation/events/`
2. **Interfaces** → Appropriate layer package
3. **Strategy Implementations** → `strategy/{type}/`
4. **Pipeline Stages** → `processing/stages/`
5. **Domain Models** → `domain/models/` or `domain/exceptions/`
6. **Configuration** → `configuration/`
7. **Minecraft-specific** → `client/`

### Architecture Validation Commands
```bash
# Before implementing in any layer, run:
./gradlew checkArchitecture

# Layer-specific validation:
./gradlew checkFoundationLayer
./gradlew checkProcessingLayer
./gradlew checkStateLayer
./gradlew checkStrategyLayer
./gradlew checkConfigurationLayer
```

## 🔄 Event Flow Between Packages

```
client/events/ → foundation/events/ → processing/pipeline/ → state/ → strategy/
```

All communication between packages MUST go through the Foundation Layer event system.

---

**Remember**: This structure ensures the complex algorithm remains maintainable and testable. Each package has a specific purpose and clear boundaries.
