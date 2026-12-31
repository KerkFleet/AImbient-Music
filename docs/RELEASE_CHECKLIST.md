# AImbient Music player checklist

This is the checklist for running the mod. The version in `gradle.properties` stays `1.0.0`.

## What you need

- **Minecraft Forge 1.20.1** (this build uses Forge 47.4.0).
- **Java 17**. Minecraft 1.20.1 runs on Java 17. A newer JDK will not launch this version of the game.
- The **client jar**. Build it with Java 17 (`./gradlew build`) and put `aimbientmusic-1.0.0.jar` in the instance `mods` folder. The jar is marked `side="BOTH"` so a server pack can include it, but music starts only on the client. A dedicated server loads the mod and does not start the pipeline.

## Config file

On the first client launch the mod writes **`config/aimbient-music.yml`**.

The values in that file come from the defaults bundled inside the jar (`music-config-defaults.yml` on the classpath). They do not come from a `src/main/resources` path in a source checkout. Edit `config/aimbient-music.yml` to change behavior. If the bundled defaults cannot be read, the game still starts and the mod uses its built-in fallbacks.

## Local tracks

Put your own audio under the config directory, in **`config/aimbient-music/tracks`**.

Wav, ogg, and mp3 files in that folder are the saved library. The mod also writes the short local tones it plays into the same folder. A missing folder is created when the client starts. A missing file does not crash the game; that track is skipped and the log records the failure.

## Vanilla music

While this mod is active, the client stops Minecraft's `MUSIC` channel (`SoundSource.MUSIC`). Vanilla music does not keep playing because another music mod is installed.

`audio.playback.disable_vanilla_music` is still in the config file and defaults to **true**. It does not leave the channel running.

## Another music mod

This mod does not depend on any other music mod. These mods do not keep `SoundSource.MUSIC`:

- `musictriggers`
- `musichud`
- `dynamicmusic`
- `ambientmusic`
- `musicplayer`

## Leaving a world

Logout and unloading the client world stop this mod's clip and cancel an in-flight `generateTrack`. That runs on the session-end events, not only on the next game tick.

If generation and the similar-track search both fail, the mod waits `music_system.strategies.cooldown.failure_cooldown_seconds` (default **60**) before trying again. That wait is not the 6–10 minute play cooldown, and it is not recorded as a successful play. A track that actually starts still uses the play cooldown.

Dimension changes use the 30 second debounce window (`strategies.debouncing.dimension.window_seconds`) because `triggers.dimension_change.debounce_enabled` is **true**.

## Remote generation

`connection.mode` is `hosted` (default), `byok_stability`, or `local_only`. Hosted requests use `connection.server_url`. The bundled default is `https://api.aimbientmusic.com`. Production uses that hardcoded host. Retired `music_system.server.*` keys are ignored.

Account tokens and API keys belong in `config/aimbient-music-credentials.yml`, not in `config/aimbient-music.yml`. Leave `hosted_account_token` empty to use the Creator-Funded Catalog. The first Hosted launch asks once before any Creator-Funded Catalog download. `local_only` makes no outbound requests.

When a play roll chooses generate, the client posts structured Minecraft context to the hosted service at `POST /v1/generate` and plays the audio that comes back. The client never sends player free text. A reuse roll still plays a similar saved track and does not call the remote API.

If generation fails, the game does not crash. Playback then uses a similar saved track when one exists, and otherwise stays silent.

This repository does not include a generation server.
