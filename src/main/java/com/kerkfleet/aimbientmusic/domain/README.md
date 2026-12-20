# 🏛️ Domain Layer

**Purpose**: Shared domain models and interfaces

## 📁 Package Structure

### `models/`
- **Contains**: Core domain interfaces and enums
- **Examples**: `IAudioTrack`, `ITrigger`, `BiomeCategory`, `TriggerType`, `PlaybackAction`
- **Rules**: Interfaces only - no implementations

### `exceptions/`
- **Contains**: Domain-specific exceptions
- **Examples**: `MusicException`, `AudioException`, `ConfigurationException`
- **Rules**: Extend standard Java exceptions, include context

## 🎯 Key Domain Concepts

### Audio Models
- Track representation
- Playback states
- Audio quality settings

### Trigger Models
- Trigger types and categories
- Context change definitions
- Trigger priority levels

### Configuration Models
- Configuration validation
- Type-safe configuration access
- Configuration change events

## 🔄 Rules
- Contains ONLY interfaces, enums, and exceptions
- NO implementations or business logic
- Must be framework-agnostic
- Shared across all layers

## 🎯 Implementation Priority
**IMPLEMENT EARLY** - Other layers depend on these definitions
