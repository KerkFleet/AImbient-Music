# AImbient Music

> AI-generated ambient music that replaces vanilla Minecraft music with immersive, context-aware soundscapes.

[![CI](https://github.com/KerkFleet/AImbient-Music/actions/workflows/ci.yml/badge.svg)](https://github.com/KerkFleet/AImbient-Music/actions/workflows/ci.yml)
[![License: All Rights Reserved](https://img.shields.io/badge/License-All%20Rights%20Reserved-blue.svg)](LICENSE.txt)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1-green.svg)](https://www.minecraft.net)
[![Forge](https://img.shields.io/badge/Forge-47.4.0+-orange.svg)](https://files.minecraftforge.net/)

## Features

- **Creator-Funded Catalog**: A complete free convenience music pack matched to biome, time, weather, combat, and dimension
- **Optional convenience service**: Paid Hosted Library Pass and on-demand generation for players who want that without extra setup
- **Local and Bring Your Own Keys (BYOK) playback**: Drop your own tracks, or use a Stability key in the credentials file. An optional LLM key can rewrite the BYOK prompt from structured scene fields
- **Optional hosted account**: Sign In from the status screen to link a hosted account. Creator-Funded Catalog, Local, and BYOK work without an account
- **YAML configuration**: Edit `config/aimbient-music.yml` after the first client launch
- **Vanilla override**: Stops Minecraft's music channel while AImbient Music is on. The toggle hotkey returns music to vanilla
- **Hotkeys**: F6 toggles AImbient Music, F7 flags and skips the playing track, and F8 opens the config screen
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

On the first client launch the mod writes `config/aimbient-music.yml` from the bundled defaults. Edit that file to change behavior. YAML options are edited in that file. Unknown and retired keys are ignored.

Open the status screen with `Mods → AImbient Music → Config` from the Title Screen or the Pause Menu. The **Open Config Screen** keybind (default **F8**) also opens that screen while in a world with no other screen open. The status screen shows playback state. **Open Config Folder** opens the config directory. **Sign In** or **Account** opens the hosted account screen. **Docs** asks before opening `https://aimbientmusic.com/docs`. Forge's Mods list uses that same docs URL.

Default hotkeys, all rebindable in `Options → Controls` under **AImbient Music**:

- **F6** Toggle AImbient Music On/Off. Writes `music_system.player_settings.enabled`. Off fades the current track over 2 s, stops new AImbient playback and generation, and returns music to vanilla. On resumes normal playback. The setting persists across world leaves and game restarts. Missing or invalid values mean on.
- **F7** Flag & Skip Track. Records the playing track in `config/aimbient-music/flagged-tracks.yml` and skips it with a 1.5 s fade. The audio file is not deleted. Further F7 presses wait until 2 s after the next track starts.
- **F8** Open Config Screen. Existing players whose open-config key is still unbound keep that binding. Set F8 or use **Reset** on that row in Controls.

Settings that exist in the YAML file include:

- **Enabled** — `music_system.player_settings.enabled` (default `true`). `false` turns AImbient Music off until it is turned on again.
- **Volume** — `music_system.audio.volume.master` (0.0–1.0, default `1.0`). Playback always follows Minecraft's Master and Music sliders.
- **Fade timing** — `music_system.audio.playback.fade_in_duration` (default `auto`, or a fixed fade of `0.5`–`15.0` seconds) and `music_system.audio.playback.fade_out_duration` (default `6.0`, range `1.0`–`15.0`). `auto` keeps a random 2.0–6.0 s ambient start fade. Hard combat and boss starts, crossfades, and loop crossfades keep their own timings.
- **Music frequency** — `music_system.player_settings.music_frequency`: `sparse`, `balanced`, `frequent`, or `continuous` (default `balanced`).
- **Track length** — `music_system.player_settings.track_length`: `short`, `dynamic`, or `long` (default `dynamic`).
- **Generation frequency** — `music_system.player_settings.generation_frequency` (0–100, default `100`). `0` means library reuse only.
- **Combat Intensity** — `music_system.player_settings.combat_intensity`: `low`, `normal`, or `high` (default `normal`). Missing or invalid values use `normal`. The status screen cycle button changes and saves this value. Combat music starts when combat is active and at least one row of this table is met:

  | Condition | Low | Normal | High |
  | --- | --- | --- | --- |
  | Counting aggro mobs | 4+ | 3+ | 2+ |
  | One basic mob engaged | 12 s | 10 s | 8 s |
  | One tough mob engaged | 6 s | 6 s | 6 s |
  | Mob damage within 5 s | 8 HP | 6 HP | 4 HP |

  A tough mob needs 6 s of continuous engagement at every intensity, unless another row is met first. Each mob has its own timer. That timer resets when the mob stops counting. Changing Combat Intensity during a fight applies at the next combat decision and does not cut current combat music.
- **Combat generation wait** — `music_system.algorithm.combat_detection.generation_wait_seconds` (default `8.0`). Missing or unset uses 8 s. Ambient and boss generation waits stay 20 s.
- **Combat play floor** — `music_system.algorithm.combat_detection.min_play_seconds` (default `15.0`, range `15.0`-`45.0`). Missing or unset uses 15 s. If combat ends before combat music has played 15 s, the current track keeps playing until 15 s, then the 6 s fade starts. If combat ends at or after 15 s, the 6 s fade starts immediately. Combat ends after a 5 s quiet wait once no counting aggro remains. During that wait or the minimum-play hold, counting aggro returning, an aggro mob hitting the player, the player hitting a hostile or angry neutral, or a hostile or aggro mob trading damage keeps the same combat track. Nearby mobs that are not counting, hits on passives or unprovoked neutrals, and fall, lava, fire, or drowning damage do not cancel the wait. After a cancel, a new full 5 s quiet wait starts once those signals are gone again.
- **Combat and boss loop cap** — `music_system.algorithm.combat_detection.loop_cap` (default `3`, range `1`-`10`). Missing or unset uses 3.
- **Post-combat re-entry cooldown** — `music_system.algorithm.combat_detection.reentry_cooldown_seconds` (default `60.0`, range `45.0`-`60.0`). Missing or unset uses 60 s. Boss starts ignore this cooldown.
- **Continuous combat stretch** — `music_system.algorithm.combat_detection.marathon_seconds` (default `420.0`, range `360.0`-`480.0`). Missing or unset uses 7 min.
- **Marathon combat breather** — `music_system.algorithm.combat_detection.marathon_breather_seconds` (default `150.0`, range `120.0`-`180.0`). Missing or unset uses 150 s. Boss starts ignore this cooldown.
- **Custom biome tags** — extra namespaced tags that map a biome to one category. Defaults are empty lists. Built-in matching still covers vanilla and common modded biome tags. These lists only add mappings; removing an old default entry does not remove built-in matching. A leading `#` is optional. Invalid entries are skipped. Custom tags are checked before built-in matching. If several lists match, priority is `cave_tags`, `savanna_tags`, `jungle_tags`, `swamp_tags`, `forest_tags`, `mountain_tags`, `desert_tags`, `frozen_tags`, `water_tags`, then `plains_tags`. Edits apply on the next world join. See [docs/BIOME_TAG_API.md](docs/BIOME_TAG_API.md).
  - `music_system.algorithm.biome_categorization.forest_tags`
  - `music_system.algorithm.biome_categorization.plains_tags`
  - `music_system.algorithm.biome_categorization.mountain_tags`
  - `music_system.algorithm.biome_categorization.desert_tags`
  - `music_system.algorithm.biome_categorization.jungle_tags`
  - `music_system.algorithm.biome_categorization.savanna_tags`
  - `music_system.algorithm.biome_categorization.water_tags`
  - `music_system.algorithm.biome_categorization.frozen_tags`
  - `music_system.algorithm.biome_categorization.swamp_tags`
  - `music_system.algorithm.biome_categorization.cave_tags`
- **Catalog download cache** — `connection.free_pack_cache_mb` (default `0`, unlimited). A positive integer caps downloaded Creator-Funded Catalog tracks in MB. Oldest played tracks are removed first, never the playing track. Players manage disk space.
- **Debug logging** — `music_system.debug.enable_logging`. Per-second tick, gather, and biome-tag lines also need the matching `music_system.debug.log_components.*` flag.

`connection.mode` is `hosted` (default), `byok_stability`, or `local_only`. A mode change in YAML applies on the next world join or session start. Change the mode in the YAML file through **Open Config Folder**. There is no in-game mode cycle button.

Hosted with an empty account token uses the Creator-Funded Catalog. The first Hosted launch asks once before any Creator-Funded Catalog download. Accept stores `connection.free_pack_download_consent: accepted` and then downloads. Decline stores `declined`, switches `connection.mode` to `local_only`, and starts no pack download. Later launches honor that saved choice. Paid Hosted is an optional convenience service. `byok_stability` with an empty key plays local tracks and shows `BYOK key missing`. `local_only` never opens a network connection.

Optional `llm_api_key` in the credentials file enables a BYOK LLM music director. Leave it blank to keep the cleaned deterministic prompt. The chat-completions host is `api.openai.com`. `connection.llm_model` sets the model. A Stability key alone is enough for BYOK generation. If the LLM call times out or returns unusable text, generation continues with the cleaned prompt.

`connection.stability.model` chooses the BYOK model. The default `stable-audio-3` asks the remote API to start generation and then downloads the finished WAV. Set `stable-audio-2.5` to keep that model's single text-to-audio response.

`connection.stability.hourly_generation_cap` limits BYOK generation requests sent per rolling hour. The default is 20. The request that reaches the cap is sent. Later requests in that hour wait until the window slides. Saved tracks keep playing.

Flag & Skip (default **F7**) records the playing track in `config/aimbient-music/flagged-tracks.yml` and skips it. The audio file is not deleted. To allow that track again, delete the entry or the file, then restart the game or rejoin the world. There is no in-game unflag button.

Offline players can drop `.ogg` or `.wav` files into `config/aimbient-music/tracks` through **Open Config Folder**. To install the whole Creator-Funded Catalog of AI-generated music before the first online launch, download `aimbient-creator-funded-catalog.zip`, unzip it, and copy the `.ogg` files and their `.json` sidecars into `config/aimbient-music/tracks`. This mod has no in-game zip downloader.

Hosted account sign-in is optional. On the status screen, **Sign In** appears when no account token is saved, and **Account** appears when a token is saved. Opening that screen makes no network request. **Start Sign In** shows a short code. **Open Browser** opens the AImbient Music sign-in page, where you approve the link. **Copy Code** and **Copy Link** copy those values. No passwords or payment details are entered in Minecraft. Creator-Funded Catalog, Local, and BYOK work without an account. When a token is saved, **Account** shows account status, **Open Account Page**, and **Sign Out**.

Keep `config/aimbient-music-credentials.yml` private. Modpack authors must exclude that file from exports. Sign-in writes the hosted account token into that same file.

Generation and save errors can post a one-time client chat notice prefixed `[AImbient]`. Each error type posts once per game session. A game session lasts from launching Minecraft until closing it. Death, leaving a world, and joining or rejoining a world do not reset the notice. An error while you are not in a world shows once when you next enter a world. Timeouts and errors that recover on their own post nothing. Notices say what failed and what still works, and they never include keys, tokens, or response bodies. The English defaults are:

- Prompt enhancement is off because the OpenAI key was rejected. Music still generates normally.
- New music generation is off for this session because the Stability key was rejected. Saved tracks still play.
- New music generation is off for this session because Stability is out of credits or reported a billing error. Check your Stability account. Saved tracks still play.
- Hosted generation is unavailable because your sign-in expired or is invalid. Sign in again from the AImbient screen. Saved tracks still play.
- You are out of Hosted credits. Saved tracks and catalog tracks still play.
- Your Library Pass has ended. Saved tracks and catalog tracks still play.
- The Hosted service can't be reached. Saved tracks will play until the service is back.
- AImbient couldn't save a track because the disk is full or the folder isn't writable. Previously saved tracks still play.
- BYOK generation reached the hourly cap. Saved tracks keep playing.
- BYOK generation paused after repeated failures. Saved tracks keep playing.
- Hosted generation is rate limited. Saved tracks keep playing.
- Hosted generation reached the spend cap. Saved tracks keep playing.

## Network disclosure

The client may connect to `api.aimbientmusic.com` and `cdn.aimbientmusic.com` for the hosted service and Creator-Funded Catalog after the one-time download consent is accepted, optionally to `api.stability.ai` when BYOK is enabled, and optionally to `api.openai.com` when `llm_api_key` is set. Download and redirect targets must use those hosts. `local_only` makes no outbound requests. Only structured Minecraft context is sent. The mod does not send player free text. Sign-in contacts the hosted service only after **Start Sign In**.

Copy-ready listing bullet:

> **Optional account sign-in:** The in-game Sign In button lets you link an optional hosted account. It shows a short code and opens the AImbient Music sign-in page in your web browser, where you approve the link. No passwords or payment details are entered in Minecraft. The mod works fully without an account using the Creator-Funded Catalog, Local mode, or Bring Your Own Keys (BYOK). Keep `config/aimbient-music-credentials.yml` private and exclude it from modpack exports.

## Architecture

The mod uses a 5-layer hybrid architecture:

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
- Aggro combat, Combat Intensity, a 15 s combat play floor, and a 5 s quiet wait
- One-time session chat notices for generation and save errors
- Similarity-based track selection, cooldowns, and probability rolls
- Connection modes, Creator-Funded Catalog selection, and offline local fallback
- Status screen from Forge Mods Config, the Open Config Screen keybind, Sign In, Account, Sign Out, Docs, and the config-folder opener
- F6 toggle, F7 Flag & Skip, unlimited catalog download cache, and custom biome tag lists

This repository does not ship a generation server or bundled music library.

## License

Copyright (c) 2025-2026 KerkFleet. All rights reserved. See [LICENSE.txt](LICENSE.txt).

## Acknowledgments

- **Minecraft Forge** team for the modding framework
- **AI Music Generation** community for inspiration and techniques

## Support

- **Issues**: [GitHub Issues](https://github.com/KerkFleet/AImbient-Music/issues)
