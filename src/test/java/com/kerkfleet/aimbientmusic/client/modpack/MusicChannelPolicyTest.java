package com.kerkfleet.aimbientmusic.client.modpack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MusicChannelPolicyTest {

    @Test
    @DisplayName("A known music mod does not keep SoundSource.MUSIC")
    void knownModDoesNotKeepTheChannel() {
        assertEquals(MusicChannelAction.STOP, MusicChannelPolicy.decide(true, true, false));
        assertEquals(MusicChannelAction.STOP, MusicChannelPolicy.decide(false, true, false));
    }

    @Test
    @DisplayName("Vanilla music is stopped while this mod is active")
    void stopsWhileThisModIsActive() {
        assertEquals(MusicChannelAction.STOP, MusicChannelPolicy.decide(true, true, true));
        assertEquals(MusicChannelAction.STOP, MusicChannelPolicy.decide(false, true, true));
        assertEquals(MusicChannelAction.STOP, MusicChannelPolicy.decide(false, false, false));
        assertEquals(MusicChannelAction.STOP, MusicChannelPolicy.decide(true, false, false));
    }
}
