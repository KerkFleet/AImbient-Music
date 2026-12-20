# 🏗️ Foundation Layer

**Purpose**: Event infrastructure and external integrations

## 📁 Package Structure

### `events/`
- **Contains**: All MusicEvent subclasses
- **Examples**: `ContextTickEvent`, `TriggerDetectedEvent`, `StateTransitionEvent`, `TrackPlaybackEvent`
- **Rules**: Events MUST be immutable and extend `MusicEvent`

### `eventbus/`
- **Contains**: Event system interfaces and implementations
- **Examples**: `IMusicEventBus`, `EventHandler<T>`, `ForgeEventBusAdapter`
- **Rules**: ALL layer communication MUST go through this event system

### `infrastructure/`
- **Contains**: External system integrations
- **Examples**: `ServerConnector`, `FileManager`, `AudioEngine`
- **Rules**: All external dependencies (Minecraft, HTTP, File I/O) live here

## 🚫 What NOT to Put Here
- Business logic (belongs in Processing/Strategy layers)
- Configuration management (belongs in Configuration layer)
- State management (belongs in State layer)

## 🎯 Implementation Priority
**IMPLEMENT FIRST** - Other layers depend on this foundation
