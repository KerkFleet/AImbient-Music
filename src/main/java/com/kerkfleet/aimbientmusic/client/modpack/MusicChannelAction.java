package com.kerkfleet.aimbientmusic.client.modpack;

/**
 * What the client should do with Minecraft's music channel.
 */
public enum MusicChannelAction {
    /** Unused. This mod does not leave {@code SoundSource.MUSIC} to another music mod. */
    YIELD,
    /** Stop {@code SoundSource.MUSIC} so vanilla music does not play over this mod. */
    STOP,
    /** Do not touch the music channel. */
    LEAVE
}
