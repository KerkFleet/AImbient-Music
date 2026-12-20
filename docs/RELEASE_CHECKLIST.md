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

When `config/aimbient-music.yml` has both a server URL and an API key, and the existing new-versus-reuse roll chooses generate, the mod posts that context to the server and plays the audio bytes that come back. The roll is `music_system.strategies.track_selection.generation.new_generation_probability` (default **0.3**). There is no second probability. A reuse roll still plays a similar saved track and does not call the server.

Set these in `config/aimbient-music.yml`:

- `music_system.server.current_url` — the exact URL the mod POSTs to. The bundled default is `https://api.aimbient-music.com`. `default_url` is not read for the request.
- `music_system.server.auth.api_key` — the raw key. Leave it empty to stay on this machine. The mod does not ship a key.
- `music_system.strategies.track_selection.generation.new_generation_probability` — chance that a successful play roll generates a new track instead of reusing one. Default `0.3`.

Request timeout is `music_system.server.api.timeout_seconds` (default 30). The mod sends one HTTP/1.1 POST and does not follow redirects. `max_retries` is not used, so a failed call is not repeated.

If the POST fails, the game does not crash. Playback then uses a similar saved track when one exists, and otherwise stays silent. The local tone is not substituted for a failed remote call.

If the URL is blank or the key is blank, the mod does not open a socket. It can still play a short local tone. A missing key or an empty URL inside the HTTP connector itself also fails the request instead of throwing, so the same similar-track-then-silence path runs when that connector is used directly.

This repository does not include a generation server, and this change does not check that any host accepts the request below. The body the client saves is played as a WAV.

### Request contract

```
POST <music_system.server.current_url>
Content-Type: application/json
Accept: application/octet-stream
Authorization: Bearer <api_key>
X-API-Key: <api_key>
```

```json
{
  "durationSeconds": 30,
  "context": {
    "biome": "plains",
    "weather": "clear",
    "timeOfDay": "day",
    "dimension": "overworld",
    "underground": false,
    "activity": "exploring",
    "heightBand": "surface",
    "structure": null,
    "combat": false,
    "boss": false,
    "healthLevel": "high",
    "nearbyMobCount": 0,
    "lightLevel": 15,
    "equipment": "exploration",
    "mounted": false
  }
}
```

`durationSeconds` is the connector maximum, 30. `biome` is the biome category config key. A successful response is HTTP 200–299 whose body is the audio bytes (PCM WAV is what the local player can play). Any other HTTP status, an empty body, or a connection error is a failed generation.
