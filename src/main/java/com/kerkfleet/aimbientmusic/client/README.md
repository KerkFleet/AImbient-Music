# Client integration

Minecraft-specific code for the modpack shell. This is not a sixth architecture layer.

## What lives here

- `events/ClientEvents` — client tick, logout, toggle, flag and skip, and the in-world Open Config Screen keybind
- `modpack/` — known music-mod ids and the yield / stop decision for `SoundSource.MUSIC`
- `shell/` — tick plan and client-only startup (`DistExecutor` is the only caller)
- `audio/VanillaMusicSilencer` — stops `SoundSource.MUSIC` on the live client
- `audio/BundledSoundCatalog` — does not register `SoundEvent`s when the ogg is missing
- `gui/` — status screen that reads config and opens the config folder
- `shell/ClientModLifecycle` — registers Forge Mods → Config so the status screen opens from the Title Screen and Pause Menu
- `MinecraftGameStateGatherer` — raw client state for the pipeline

The music pipeline still starts through `MusicSystemManager`. This package calls `getConfigManager`, `onGameTick`, `isInitialized`, and `shutdown`.

## Modpack rules

Known music mods (`musictriggers`, `musichud`, `dynamicmusic`, `ambientmusic`, `musicplayer`) are detected with `ModList.isLoaded` only. There is no dependency on them. When one is loaded, this mod still stops `SoundSource.MUSIC` while AImbient Music is on. The F6 toggle returns music to vanilla.

A dedicated server loads the mod and does not start the client pipeline. `ClientEvents` is registered once, from client setup. Logout and client-level unload stop claimed audio.

Client combat counts aggro from synced mob signals, line of sight, and damage traded with the player. Nearby hostiles that are not counting do not start or hold combat. Combat ends after a 5 s quiet wait. Session error notices post as client chat with the `[AImbient]` prefix, once per game session per error type. Nearby structures use the structure registry id, not the shared structure type, and only already-loaded chunks within two chunks of the player are read.
