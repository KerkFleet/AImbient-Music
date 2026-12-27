# AImbient Music

> AI-generated ambient music that replaces vanilla Minecraft music with immersive, context-aware soundscapes.

[![CI](https://github.com/KerkFleet/AImbient-Music/actions/workflows/ci.yml/badge.svg)](https://github.com/KerkFleet/AImbient-Music/actions/workflows/ci.yml)
[![License: All Rights Reserved](https://img.shields.io/badge/License-All%20Rights%20Reserved-blue.svg)](LICENSE.txt)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1-green.svg)](https://www.minecraft.net)
[![Forge](https://img.shields.io/badge/Forge-47.4.0+-orange.svg)](https://files.minecraftforge.net/)

## Features

- **Free Music Pack**: A complete free convenience music pack matched to biome, time, weather, combat, and dimension
- **Optional convenience service**: Paid Hosted Library Pass and on-demand generation for players who want that without extra setup
- **Local and BYOK playback**: Drop your own tracks, or use a Stability key in the credentials file. An optional LLM key can rewrite the BYOK prompt from structured scene fields
- **YAML configuration**: Edit `config/aimbient-music.yml` after the first client launch
- **Vanilla override**: Stops Minecraft's music channel while this mod has a playable track
- **Mod compatibility**: Detects known music mods; this mod still stops `SoundSource.MUSIC` when it owns playback

## Installation

1. **Download** a build from [Releases](https://github.com/KerkFleet/AImbient-Music/releases), or build the jar locally
2. **Install** Minecraft Forge 47.4.0 or higher for Minecraft 1.20.1
3. **Place** `aimbientmusic-1.0.0.jar` in the instance `mods` folder
4. **Launch** Minecraft. Music starts on the client. A dedicated server can load the jar and does not start the pipeline

Player setup details are in [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md).

## Development Setup

### Prerequisites

- **Java 17**
- **Minecraft 1.20.1**
- **Forge 47.4.0+**
- **Git**

### Quick Start

```bash
# Clone the repository
git clone https://github.com/KerkFleet/AImbient-Music.git
cd AImbient-Music

# Optional: generate IDE run configs and build once
./scripts/setup-dev.sh

# Run tests and code quality checks
./gradlew test check

# Build the mod JAR
./gradlew build

# Run Minecraft with the mod
./gradlew runClient
```

### Available Commands

| Command | Description |
|---------|-------------|
| `./gradlew test check` | Run unit tests and code quality checks |
| `./gradlew build` | Compile, test, and package the mod JAR |
| `./gradlew runClient` | Launch Minecraft client with the mod |
| `./gradlew runServer` | Start a dedicated server |
| `./gradlew clean` | Clean build artifacts |
| `./gradlew runData` | Generate data files |
| `./gradlew jacocoTestReport` | Generate the JaCoCo coverage report |

## Configuration

On the first client launch the mod writes `config/aimbient-music.yml` from the bundled defaults. Edit that file to change behavior. There is no Forge in-game config screen for these options.

The pause-screen status button (and the unbound `Open AImbient Music Status` key) shows playback state and can open the config folder.

Settings that exist in the YAML file include:

- **Volume** — `music_system.audio.volume.*`, including `relative_to_minecraft` so playback follows the in-game music slider
- **Fade timing** — `music_system.audio.playback.fade_in_duration` (default `2.0`) and `fade_out_duration` (default `6.0`, range `1.0`-`15.0`)
- **Combat generation wait** — `music_system.algorithm.combat_detection.generation_wait_seconds` (default `8.0`). Missing or unset uses 8 s. Ambient and boss generation waits stay 20 s.
- **Combat play floor** — `music_system.algorithm.combat_detection.min_play_seconds` (default `25.0`, range `15.0`-`45.0`). Missing or unset uses 25 s.
- **Combat and boss loop cap** — `music_system.algorithm.combat_detection.loop_cap` (default `3`, range `1`-`10`). Missing or unset uses 3.
- **Post-combat re-entry cooldown** — `music_system.algorithm.combat_detection.reentry_cooldown_seconds` (default `60.0`, range `45.0`-`60.0`). Missing or unset uses 60 s. Boss starts ignore this cooldown.
- **Continuous combat stretch** — `music_system.algorithm.combat_detection.marathon_seconds` (default `420.0`, range `360.0`-`480.0`). Missing or unset uses 7 min.
- **Marathon combat breather** — `music_system.algorithm.combat_detection.marathon_breather_seconds` (default `150.0`, range `120.0`-`180.0`). Missing or unset uses 150 s. Boss starts ignore this cooldown.
- **New generation probability** — `music_system.strategies.track_selection.generation.new_generation_probability` (default `0.3`)
- **Playback frequency** — `music_system.strategies.cooldown.frequency_setting`: `rare`, `normal`, or `frequent`
- **Debug logging** — `music_system.debug.enable_logging`. Per-second tick, gather, and biome-tag lines also need the matching `music_system.debug.log_components.*` flag.

`connection.mode` is `hosted` (default), `byok_stability`, or `local_only`. A mode change in YAML applies on the next world join or session start. Change the mode in the YAML file through **Open Config Folder**. There is no in-game mode cycle button.

Hosted with an empty account token uses the Free Music Pack. The first Hosted launch asks once before any Free Music Pack download. Accept stores `connection.free_pack_download_consent: accepted` and then downloads. Decline stores `declined`, switches `connection.mode` to `local_only`, and starts no pack download. Later launches honor that saved choice. Paid Hosted is an optional convenience service. `byok_stability` with an empty key plays local tracks and shows `BYOK key missing`. `local_only` never opens a network connection.

Optional `llm_api_key` in the credentials file enables a BYOK LLM music director. Leave it blank to keep the cleaned deterministic prompt. The chat-completions host is `api.openai.com`. `connection.llm_model` sets the model. A Stability key alone is enough for BYOK generation. If the LLM call times out or returns unusable text, generation continues with the cleaned prompt.

`connection.stability.model` chooses the BYOK model. The default `stable-audio-3` asks the remote API to start generation and then downloads the finished WAV. Set `stable-audio-2.5` to keep that model's single text-to-audio response.

`connection.stability.hourly_generation_cap` limits BYOK generation requests sent per rolling hour. The default is 20. The request that reaches the cap is sent. Later requests in that hour wait until the window slides. Saved tracks keep playing.

Offline players can drop `.ogg` or `.wav` files into `config/aimbient-music/tracks` through **Open Config Folder**. To install the whole Free Music Pack of AI-generated music before the first online launch, download `aimbient-free-music-pack.zip`, unzip it, and copy the `.ogg` files and their `.json` sidecars into `config/aimbient-music/tracks`. This mod has no in-game zip downloader.

Keep `config/aimbient-music-credentials.yml` private. Modpack authors must exclude that file from exports.

## Network disclosure

The client may connect to `api.aimbientmusic.com` and `cdn.aimbientmusic.com` for the hosted service and Free Music Pack catalog after the one-time download consent is accepted, optionally to `api.stability.ai` when BYOK is enabled, and optionally to `api.openai.com` when `llm_api_key` is set. Download and redirect targets must use those hosts. `local_only` makes no outbound requests. Only structured Minecraft context is sent. The mod does not send player free text.

## Architecture

The mod uses the 5-layer hybrid architecture described in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md):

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

Client-only Minecraft integration lives under `com.kerkfleet.aimbientmusic.client` and is not a sixth architecture layer.

## Testing

- **Unit tests**: JUnit 5 and Mockito
- **Architecture tests**: ArchUnit checks for the layer rules
- **Code coverage**: JaCoCo reports in `build/reports/jacoco/`
- **Code quality**: Checkstyle and SpotBugs

```bash
./gradlew test check
./gradlew jacocoTestReport
```

## Contributing

This repository has no separate `CONTRIBUTING.md`. Use this workflow:

1. Fork the repository
2. Create a branch from `master`
3. Make the change and run `./gradlew test check`
4. Open a pull request targeting `master`

Pull requests merge to `master` after review and green CI.

### Code Style

- Follow the included Checkstyle configuration
- Write JavaDoc for public APIs
- Include unit tests for new functionality

## Current Status

Implemented in this repository:

- Mod structure, YAML configuration, and the 5-layer pipeline
- Client audio playback, vanilla music silencing, and local track loading
- Context gathering and trigger detection
- Similarity-based track selection, cooldowns, and probability rolls
- Connection modes, Free Music Pack catalog selection, and offline local fallback
- Pause-screen status UI and config-folder opener

This repository does not ship a generation server or bundled music library.

## License

Copyright (c) 2025-2026 KerkFleet. All rights reserved. See [LICENSE.txt](LICENSE.txt).

## Acknowledgments

- **Minecraft Forge** team for the modding framework
- **AI Music Generation** community for inspiration and techniques

## Support

- **Issues**: [GitHub Issues](https://github.com/KerkFleet/AImbient-Music/issues)
