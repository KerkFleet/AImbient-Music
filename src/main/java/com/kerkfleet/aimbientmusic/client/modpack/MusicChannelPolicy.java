package com.kerkfleet.aimbientmusic.client.modpack;

/**
 * Decides what this mod does with {@code SoundSource.MUSIC}.
 *
 * While this mod is active the channel is stopped. Another installed music
 * mod does not leave vanilla music running, and the vanilla-disable flag
 * does not leave it running either.
 */
public final class MusicChannelPolicy {

    private MusicChannelPolicy() {
    }

    /**
     * @param disableVanillaMusic  retained for callers; does not leave the channel running
     * @param knownMusicModLoaded  retained for callers; does not leave the channel running
     * @param optedOutOfYielding   retained for callers; does not leave the channel running
     * @return {@link MusicChannelAction#STOP}
     */
    public static MusicChannelAction decide(boolean disableVanillaMusic, boolean knownMusicModLoaded,
            boolean optedOutOfYielding) {
        return MusicChannelAction.STOP;
    }
}
