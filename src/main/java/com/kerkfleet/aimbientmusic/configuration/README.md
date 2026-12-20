# ⚙️ Configuration Layer

**Purpose**: Allows runtime modification without code changes

## 📁 What Belongs Here

### Core Configuration
- `IConfigurationManager.java` - Main configuration interface
- `ConfigurationSource.java` - Configuration source abstraction
- `ConfigPath.java` - Type-safe configuration paths
- `ConfigurationSection.java` - Configuration section handling
- `MusicConfigDefaults.java` - Default configuration values

## 📋 Required Configuration Sections

### `algorithm`
- Pipeline configuration
- Stage enabling/disabling
- Processing parameters

### `state_machine`
- State transition rules
- Timeout configurations
- State-specific behaviors

### `strategies`
- Strategy selection (which implementations to use)
- Strategy-specific parameters
- Runtime strategy swapping settings

### `triggers`
- Trigger probabilities and settings
- Context sensitivity levels
- Trigger combination rules

### `audio`
- Audio system settings
- Volume levels, fade durations
- Audio quality settings

### `server`
- External server configuration
- API endpoints and authentication
- Retry and timeout settings

## 🔄 Rules
- ALL behavior parameters MUST be configurable
- Configuration changes MUST publish events
- MUST support hot-reloading
- Configuration MUST validate on load
- Use YAML format (NOT Forge's TOML config)

## 🎯 Implementation Priority
**IMPLEMENT SECOND** - Needed early for strategy configuration
