package com.kerkfleet.aimbientmusic.client.shell;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.client.audio.MusicSourceControl;
import com.kerkfleet.aimbientmusic.client.modpack.ForgeModListProbe;
import com.kerkfleet.aimbientmusic.client.modpack.KnownMusicMods;
import com.kerkfleet.aimbientmusic.client.modpack.ModLoadedProbe;
import com.kerkfleet.aimbientmusic.client.modpack.MusicChannelAction;
import com.kerkfleet.aimbientmusic.client.modpack.MusicChannelPolicy;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;

/**
 * Client-side music channel and tick decisions.
 * The pipeline still runs through {@code MusicSystemManager.onGameTick}.
 * While a player and level are present, {@code SoundSource.MUSIC} is stopped
 * even if another music mod is installed.
 */
public final class ClientMusicShell {

    private static volatile ClientMusicShell active;

    private final ModLoadedProbe probe;
    private final YieldPreference yieldPreference;
    private MusicChannelAction lastAction;
    private boolean claimedMusic;

    public ClientMusicShell(ModLoadedProbe probe, YieldPreference yieldPreference) {
        this.probe = probe == null ? modId -> false : probe;
        this.yieldPreference = yieldPreference == null ? new YieldPreference() : yieldPreference;
    }

    public static ClientMusicShell get() {
        ClientMusicShell current = active;
        if (current == null) {
            current = new ClientMusicShell(new ForgeModListProbe(), new YieldPreference());
            active = current;
        }
        return current;
    }

    public static void install(ClientMusicShell shell) {
        if (shell != null) {
            active = shell;
        }
    }

    public YieldPreference yieldPreference() {
        return yieldPreference;
    }

    public boolean knownMusicModLoaded() {
        return KnownMusicMods.anyLoaded(probe);
    }

    public MusicChannelAction currentAction(boolean disableVanillaMusic) {
        return MusicChannelPolicy.decide(disableVanillaMusic, knownMusicModLoaded(), yieldPreference.hasOptedOut());
    }

    /**
     * One client tick. A missing player or level stops claimed audio and skips the pipeline.
     */
    public void acceptClientTick(boolean playerPresent, boolean levelPresent, long gameTime,
            boolean disableVanillaMusic, boolean systemReady, MusicSourceControl control, Runnable pipelineTick) {
        try {
            if (!playerPresent || !levelPresent) {
                onSessionEnded(control);
                return;
            }
            applyChannel(currentAction(disableVanillaMusic), control);
            if (gameTime % 20L != 0L || !systemReady) {
                return;
            }
            if (pipelineTick != null) {
                pipelineTick.run();
            }
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Error during client tick processing", failure);
        }
    }

    /**
     * Logout or world leave. Stops audio only when this mod had claimed the music channel.
     */
    public void onSessionEnded(MusicSourceControl control) {
        try {
            if (!claimedMusic) {
                return;
            }
            safeStop(control);
            claimedMusic = false;
            lastAction = MusicChannelAction.LEAVE;
            AImbientMusic.LOGGER.info("Stopped music channel after leaving the world");
        } catch (Exception failure) {
            claimedMusic = false;
            AImbientMusic.LOGGER.error("Error stopping audio on world leave", failure);
        }
    }

    public void releaseClaimWithoutStopping() {
        boolean wasClaimed = claimedMusic || lastAction == MusicChannelAction.STOP;
        claimedMusic = false;
        lastAction = MusicChannelAction.LEAVE;
        if (wasClaimed) {
            AImbientMusic.LOGGER.info("Vanilla music left to Minecraft");
        }
    }

    private void applyChannel(MusicChannelAction action, MusicSourceControl control) {
        if (action != lastAction) {
            AImbientMusic.LOGGER.debug("Music channel action: {}", action);
            if (action == MusicChannelAction.YIELD) {
                AImbientMusic.LOGGER.info("Known music mod loaded; yielding SoundSource.MUSIC");
            } else if (action == MusicChannelAction.STOP) {
                AImbientMusic.LOGGER.info("Stopping SoundSource.MUSIC");
            }
            lastAction = action;
        }
        if (action == MusicChannelAction.STOP) {
            safeStop(control);
            claimedMusic = true;
            return;
        }
        claimedMusic = false;
    }

    private void safeStop(MusicSourceControl control) {
        if (control == null) {
            return;
        }
        try {
            control.stopMusic();
        } catch (Throwable failure) {
            AImbientMusic.LOGGER.warn("Could not stop SoundSource.MUSIC: {}", failure.toString());
        }
    }
}
