# AImbient Music player checklist

This is the checklist for running the mod. The version in `gradle.properties` stays `1.0.0`.

## What you need

- **Minecraft Forge 1.20.1** (this build uses Forge 47.4.0).
- **Java 17**. Minecraft 1.20.1 runs on Java 17. A newer JDK will not launch this version of the game.
- The **client jar**. Build it with Java 17 (`./gradlew build`) and put `aimbientmusic-1.0.0.jar` in the instance `mods` folder. The jar is marked `side="BOTH"` so a server pack can include it, but music starts only on the client. A dedicated server loads the mod and does not start the pipeline.

## Config file

On the first client launch the mod writes **`config/aimbient-music.yml`**.

The values in that file come from the defaults bundled inside the jar (`music-config-defaults.yml` on the classpath). They do not come from a `src/main/resources` path in a source checkout. Edit `config/aimbient-music.yml` to change behavior. If the bundled defaults cannot be read, the game still starts and the mod uses its built-in fallbacks.

**Combat Intensity** — `music_system.player_settings.combat_intensity`: `low`, `normal`, or `high` (default `normal`). Missing or invalid values use `normal`. The status screen cycle button changes and saves this value. Combat music starts when combat is active and at least one row of this table is met:

| Condition | Low | Normal | High |
| --- | --- | --- | --- |
| Counting aggro mobs | 4+ | 3+ | 2+ |
| One basic mob engaged | 12 s | 10 s | 8 s |
| One tough mob engaged | 6 s | 6 s | 6 s |
| Mob damage within 5 s | 8 HP | 6 HP | 4 HP |

A tough mob needs 6 s of continuous engagement at every intensity, unless another row is met first. Each mob has its own timer. That timer resets when the mob stops counting. Changing Combat Intensity during a fight applies at the next combat decision and does not cut current combat music.

**Combat play floor** — `music_system.algorithm.combat_detection.min_play_seconds` (default `15.0`, range `15.0`-`45.0`). Missing or unset uses 15 s. If combat ends before combat music has played 15 s, the current track keeps playing until 15 s, then the 6 s fade starts. If combat ends at or after 15 s, the 6 s fade starts immediately. Combat ends after a 5 s quiet wait once no counting aggro remains. During that wait or the minimum-play hold, counting aggro returning, an aggro mob hitting the player, the player hitting a hostile or angry neutral, or a hostile or aggro mob trading damage keeps the same combat track. Nearby mobs that are not counting, hits on passives or unprovoked neutrals, and fall, lava, fire, or drowning damage do not cancel the wait. After a cancel, a new full 5 s quiet wait starts once those signals are gone again.

## Session error notices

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

## Local tracks

Put your own audio under the config directory, in **`config/aimbient-music/tracks`**.

Wav, ogg, and mp3 files in that folder are the saved library. The mod also writes the short local tones it plays into the same folder. A missing folder is created when the client starts. A missing file does not crash the game; that track is skipped and the log records the failure.

## Vanilla music

While AImbient Music is on, the client stops Minecraft's `MUSIC` channel (`SoundSource.MUSIC`). Vanilla music does not keep playing because another music mod is installed. The F6 toggle, or `music_system.player_settings.enabled: false`, turns AImbient Music off and returns music to vanilla.

## Another music mod

This mod does not depend on any other music mod. These mods do not keep `SoundSource.MUSIC`:

- `musictriggers`
- `musichud`
- `dynamicmusic`
- `ambientmusic`
- `musicplayer`

## Leaving a world

Logout and unloading the client world stop this mod's clip and cancel an in-flight `generateTrack`. That runs on the session-end events, not only on the next game tick.

If generation and the similar-track search both fail, the game does not crash. Playback uses a similar saved track when one exists, and otherwise stays silent until the next selection.

A dimension change is accepted immediately and can start a new track. There is no separate dimension debounce setting.

## Remote generation

`connection.mode` is `hosted` (default), `byok_stability`, or `local_only`. Hosted requests use `connection.server_url`. The bundled default is `https://api.aimbientmusic.com`. Production uses that hardcoded host. Retired `music_system.server.*` keys are ignored.

Account tokens and API keys belong in `config/aimbient-music-credentials.yml`, not in `config/aimbient-music.yml`. Leave `hosted_account_token` empty to use the Creator-Funded Catalog. The first Hosted launch asks once before any Creator-Funded Catalog download. `local_only` makes no outbound requests.

When a play roll chooses generate, the client posts structured Minecraft context to the hosted service at `POST /v1/generate` and plays the audio that comes back. The client never sends player free text. A reuse roll still plays a similar saved track and does not call the remote API.

If generation fails, the game does not crash. Playback then uses a similar saved track when one exists, and otherwise stays silent.

This repository does not include a generation server.
