package com.kerkfleet.aimbientmusic.client.shell;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.client.audio.MusicSourceControl;
import com.kerkfleet.aimbientmusic.client.audio.VanillaMusicSuppressionPolicy;
import com.kerkfleet.aimbientmusic.client.modpack.ForgeModListProbe;
import com.kerkfleet.aimbientmusic.client.modpack.KnownMusicMods;
import com.kerkfleet.aimbientmusic.client.modpack.ModLoadedProbe;
import com.kerkfleet.aimbientmusic.client.modpack.MusicChannelAction;
import com.kerkfleet.aimbientmusic.client.modpack.MusicChannelPolicy;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;

/**
 * Client-side music channel and tick decisions.
 * The director still runs through the 1 Hz client tick.
 * While AImbient owns music, vanilla {@code minecraft:music.*} is cancelled
 * through {@code PlaySoundEvent}. {@code MusicManager.stopPlaying()} runs once
 * when ownership starts, not every tick.
 */
public final class ClientMusicShell {

    private static volatile ClientMusicShell active;
    private static final int CLIENT_TICKS_PER_SECOND = 20;

    private final ModLoadedProbe probe;
    private final YieldPreference yieldPreference;
    private MusicChannelAction lastAction;
    private boolean claimedMusic;
    private volatile boolean ownsMusic;
    private boolean loggedHandBack;
    private int clientTicks;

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
     * Whether {@code PlaySoundEvent} should cancel vanilla music right now.
     *
     * @return true while AImbient owns music
     */
    public boolean ownsMusic() {
        return ownsMusic;
    }

    /**
     * One client tick. A missing player or level stops claimed audio and skips the pipeline.
     * {@code gameTime} is ignored for the 1 Hz gate: singleplayer pause freezes
     * {@code level.getGameTime()} while client ticks keep firing.
     */
    public void acceptClientTick(boolean playerPresent, boolean levelPresent, long gameTime,
            boolean disableVanillaMusic, boolean systemReady, MusicSourceControl control, Runnable pipelineTick) {
        acceptClientTick(playerPresent, levelPresent, gameTime, disableVanillaMusic, systemReady, false,
                control, pipelineTick);
    }

    /**
     * One client tick, including the Music-slider mute flag used for hand-back.
     * The director still runs at 1 Hz from a client-tick counter, including while paused.
     */
    public void acceptClientTick(boolean playerPresent, boolean levelPresent, long gameTime,
            boolean disableVanillaMusic, boolean systemReady, boolean musicMuted, MusicSourceControl control,
            Runnable pipelineTick) {
        try {
            if (!playerPresent || !levelPresent) {
                onSessionEnded(control);
                return;
            }
            applyChannel(currentAction(disableVanillaMusic), systemReady, musicMuted, control);
            boolean due = clientTicks % CLIENT_TICKS_PER_SECOND == 0;
            clientTicks++;
            if (!due) {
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
     * Logout or world leave. Releases ownership so vanilla music can resume.
     * Does not stop {@code SoundSource.MUSIC}, so discs and other mods are left alone.
     */
    public void onSessionEnded(MusicSourceControl control) {
        try {
            clientTicks = 0;
            loggedHandBack = false;
            if (!claimedMusic && !ownsMusic) {
                return;
            }
            claimedMusic = false;
            ownsMusic = false;
            loggedHandBack = false;
            lastAction = MusicChannelAction.LEAVE;
            AImbientMusic.LOGGER.info("Released music ownership after leaving the world");
        } catch (Exception failure) {
            claimedMusic = false;
            ownsMusic = false;
            AImbientMusic.LOGGER.error("Error stopping audio on world leave", failure);
        }
    }

    /**
     * Player toggle off. Releases ownership so vanilla music can return.
     * Does not end the world session or reset the 1 Hz director gate.
     */
    public void releasePlayerDisabled() {
        boolean wasOwning = claimedMusic || ownsMusic;
        claimedMusic = false;
        ownsMusic = false;
        if (wasOwning) {
            loggedHandBack = true;
            AImbientMusic.LOGGER.info("Handing vanilla music back to Minecraft");
        }
    }

    public void releaseClaimWithoutStopping() {
        boolean wasClaimed = claimedMusic || ownsMusic || lastAction == MusicChannelAction.STOP;
        claimedMusic = false;
        ownsMusic = false;
        loggedHandBack = false;
        lastAction = MusicChannelAction.LEAVE;
        if (wasClaimed) {
            AImbientMusic.LOGGER.info("Vanilla music left to Minecraft");
        }
    }

    private void applyChannel(MusicChannelAction action, boolean systemReady, boolean musicMuted,
            MusicSourceControl control) {
        boolean optedOut = optedOutOfSuppression(action);
        boolean owns = VanillaMusicSuppressionPolicy.ownsMusic(systemReady, musicMuted, optedOut);
        if (action != lastAction) {
            AImbientMusic.LOGGER.debug("Music channel action: {}", action);
            if (action == MusicChannelAction.YIELD) {
                AImbientMusic.LOGGER.info("Known music mod loaded; yielding SoundSource.MUSIC");
            } else if (action == MusicChannelAction.STOP) {
                AImbientMusic.LOGGER.info("Suppressing vanilla minecraft:music.* while AImbient owns music");
            }
            lastAction = action;
        }
        if (owns) {
            if (!ownsMusic) {
                safeStop(control);
            }
            ownsMusic = true;
            claimedMusic = true;
            loggedHandBack = false;
            return;
        }
        if (ownsMusic || (!loggedHandBack && lastAction == MusicChannelAction.STOP)) {
            AImbientMusic.LOGGER.info("Handing vanilla music back to Minecraft");
            loggedHandBack = true;
        }
        ownsMusic = false;
        claimedMusic = false;
    }

    /**
     * Hand-back when channel policy does not keep suppression, including when
     * the existing yield preference and {@link MusicChannelPolicy} yield.
     * Current policy always returns {@code STOP}, so a known music mod does
     * not by itself restore vanilla music. Other mods' MUSIC ids still pass.
     */
    private boolean optedOutOfSuppression(MusicChannelAction action) {
        return action != MusicChannelAction.STOP;
    }

    private void safeStop(MusicSourceControl control) {
        if (control == null) {
            return;
        }
        try {
            control.stopMusic();
        } catch (Throwable failure) {
            AImbientMusic.LOGGER.warn("Could not stop vanilla MusicManager: {}", failure.toString());
        }
    }
}
