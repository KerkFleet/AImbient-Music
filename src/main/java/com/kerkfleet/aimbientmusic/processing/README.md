# ⚙️ Processing Layer

**Purpose**: Implements the main algorithm as a pipeline

## 📁 Package Structure

### `pipeline/`
- **Contains**: Pipeline infrastructure and orchestration
- **Examples**: `IPipelineStage`, `PipelineResult`, `PipelineContext`, `MusicAlgorithmPipeline`
- **Rules**: Pipeline flow MUST match Algorithm.md exactly

### `stages/` (MUST IMPLEMENT IN ORDER)
1. `ContextValidationStage` - Validate gathered context
2. `DebounceFilterStage` - Apply debouncing rules
3. `TriggerDetectionStage` - Detect triggering changes
4. `StateValidationStage` - Check state machine allows processing
5. `CooldownCheckStage` - Check cooldown/preemption rules
6. `ProbabilityRollStage` - Roll for music playback
7. `TrackSelectionStage` - Choose new vs existing track
8. `AudioProcessingStage` - Generate/load and play

### `context/`
- **Contains**: Context gathering and comparison logic
- **Examples**: `IGameContext`, `IContextGatherer`, `IContextComparator`, `ContextChangeDetector`
- **Rules**: Context gathering MUST be strategy-based

## 🔄 Communication Rules
- MUST publish events at each major decision point
- NO direct calls to other layers
- Each stage MUST be independently testable

## 🎯 Implementation Priority
**IMPLEMENT SECOND** - After Foundation Layer is complete
