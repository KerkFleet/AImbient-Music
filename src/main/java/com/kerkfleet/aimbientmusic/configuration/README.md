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
- `enabled`, `music_frequency`, `track_length`, `generation_frequency`, `combat_intensity`

`music_system.player_settings.combat_intensity` is `low`, `normal`, or `high` (default `normal`). Missing or invalid values use `normal`. Combat music starts when at least one row is met: counting aggro mobs 4+/3+/2+, one basic mob engaged 12/10/8 s, one tough mob engaged 6 s at every intensity, or mob damage within 5 s of 8/6/4 HP (Low/Normal/High). Each mob timer resets when that mob stops counting. A mid-fight change applies at the next combat decision.

### `music_system.audio`
- Volume master and playback fade, crossfade, and duck settings

### `music_system.debug`
- `enable_logging`

### `music_system.algorithm`
- Combat detection timings and the ten custom biome tag lists
- `music_system.algorithm.combat_detection.min_play_seconds` defaults to `15.0`. Missing or unset uses 15 s. Combat ends after a 5 s quiet wait once no counting aggro remains. Counting aggro returning, an aggro mob hitting the player, the player hitting a hostile or angry neutral, or a hostile or aggro mob trading damage cancels that wait and keeps the same combat track. Nearby mobs that are not counting, hits on passives or unprovoked neutrals, and fall, lava, fire, or drowning damage do not cancel the wait.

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
