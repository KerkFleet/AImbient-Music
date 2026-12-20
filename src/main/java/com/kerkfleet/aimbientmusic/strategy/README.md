# 🧩 Strategy Layer

**Purpose**: Implements specific behaviors as swappable strategies

## 📁 Package Structure

### `debouncing/`
- **Contains**: Strategies for handling rapid context changes
- **Examples**: `IDebounceStrategy`, `TimeWindowDebounceStrategy`, `ThresholdDebounceStrategy`, `HysteresisDebounceStrategy`, `AdaptiveDebounceManager`
- **Purpose**: Prevent rapid-fire music changes from jittery context

### `probability/`
- **Contains**: Strategies for probability calculations
- **Examples**: `IProbabilityStrategy`, `AdaptiveProbabilityStrategy`, `ProbabilityContext`
- **Purpose**: Determine when music should play based on configurable probability

### `selection/`
- **Contains**: Strategies for choosing tracks
- **Examples**: `ITrackSelectionStrategy`, `SimilarityBasedTrackSelector`, `TrackSelectionResult`
- **Purpose**: Choose between new vs existing tracks, handle similarity

### `cooldown/`
- **Contains**: Strategies for cooldown management
- **Examples**: `ICooldownStrategy`, `AdaptiveCooldownStrategy`, `CooldownFrequency`
- **Purpose**: Manage time between music changes

### `triggers/`
- **Contains**: Strategies for detecting context triggers
- **Examples**: `ITriggerDetector`, `BiomeTriggerDetector`, `CombatTriggerDetector`, `HeightTriggerDetector`, `CompositeTriggerDetector`
- **Purpose**: Detect when context changes should trigger music evaluation

## 🔄 Rules
- ALL algorithmic decisions MUST be strategy-based
- Strategies MUST be configurable
- MUST support runtime strategy swapping
- Each strategy type MUST have a clear interface

## 🎯 Implementation Priority
**IMPLEMENT FOURTH** - After core pipeline is working
