# Client integration

Minecraft-specific code for the modpack shell. This is not a sixth architecture layer.

## What lives here

- `events/ClientEvents` — client tick, logout, and the in-world status keybind
- `modpack/` — known music-mod ids and the yield / stop decision for `SoundSource.MUSIC`
- `shell/` — tick plan and client-only startup (`DistExecutor` is the only caller)
- `audio/VanillaMusicSilencer` — stops `SoundSource.MUSIC` on the live client
- `audio/BundledSoundCatalog` — does not register `SoundEvent`s when the ogg is missing
- `gui/` — status screen that reads config and opens the config folder
- `shell/ClientModLifecycle` — registers Forge Mods → Config so the status screen opens from the Title Screen and Pause Menu
- `MinecraftGameStateGatherer` — raw client state for the pipeline

The music pipeline still starts through `MusicSystemManager`. This package calls `getConfigManager`, `onGameTick`, `isInitialized`, and `shutdown`.

## Modpack rules

Known music mods (`musictriggers`, `musichud`, `dynamicmusic`, `ambientmusic`, `musicplayer`) are detected with `ModList.isLoaded` only. There is no dependency on them. When one is loaded, the client yields `SoundSource.MUSIC` unless the player opts out in the status screen. That choice is stored in `config/aimbient-music-client.properties`, not in the music yaml.

A dedicated server loads the mod and does not start the client pipeline. `ClientEvents` is registered once, from client setup. Logout and client-level unload stop claimed audio.

Client combat reads health drops, the last damage source, and nearby hostile health. Player hurt tick stamps stay unset on `LocalPlayer`, so they are only a fallback. Nearby zombies count as hostiles from the client entity scan, including the rendering list when the AABB query reports none. Nearby structures use the structure registry id, not the shared structure type, and only already-loaded chunks within two chunks of the player are read.
