# ⚙️ Configuration Layer

**Purpose**: Allows runtime modification without code changes

## 📁 What Belongs Here

### Core Configuration
- `IConfigurationManager.java` - Main configuration interface
- `ConfigurationSource.java` - Configuration source abstraction
- `ConfigPath.java` - Type-safe configuration paths
- `ConfigurationSection.java` - Configuration section handling
- `MusicConfigDefaults.java` - Default configuration values

## 📋 Configuration sections in the player YAML

The bundled defaults write these sections to `config/aimbient-music.yml`:

### `music_system.player_settings`
- `enabled`, `music_frequency`, `track_length`, `generation_frequency`

### `music_system.audio`
- Volume master and playback fade, crossfade, and duck settings

### `music_system.debug`
- `enable_logging`

### `music_system.algorithm`
- Combat detection timings and the ten custom biome tag lists

### `connection`
- Mode, hosted URL, Creator-Funded Catalog download settings, and optional BYOK fields

### `library`
- Local track library cache cap

## 🔄 Rules
- ALL behavior parameters MUST be configurable
- Configuration changes MUST publish events
- MUST support hot-reloading
- Configuration MUST validate on load
- Use YAML format (NOT Forge's TOML config)

## 🎯 Implementation Priority
**IMPLEMENT SECOND** - Needed early for strategy configuration
