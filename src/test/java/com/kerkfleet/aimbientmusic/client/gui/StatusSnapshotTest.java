package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.modpack.MusicChannelAction;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;

class StatusSnapshotTest {

    @Test
    @DisplayName("Missing config does not throw and does not claim vanilla music")
    void missingConfig() {
        StatusSnapshot snapshot = StatusSnapshot.read(null, false, false, false);

        assertFalse(snapshot.configAvailable());
        assertFalse(snapshot.systemReady());
        assertEquals(MusicChannelAction.STOP, snapshot.channelAction());
        assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.configMissing"));
    }

    @Test
    @DisplayName("A config read failure is shown as missing config")
    void configReadFailure() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC))
                .thenThrow(new IllegalStateException("defaults missing"));

        StatusSnapshot snapshot = StatusSnapshot.read(config, true, true, false);

        assertFalse(snapshot.configAvailable());
        assertTrue(snapshot.systemReady());
        assertEquals(MusicChannelAction.STOP, snapshot.channelAction());
    }

    @Test
    @DisplayName("Readable config reports vanilla, debug, and yield state")
    void readableConfig() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC)).thenReturn(true);
        when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(false);

        StatusSnapshot snapshot = StatusSnapshot.read(config, true, false, false);

        assertTrue(snapshot.configAvailable());
        assertTrue(snapshot.disableVanillaMusic());
        assertFalse(snapshot.debugLogging());
        assertEquals(MusicChannelAction.STOP, snapshot.channelAction());
        assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.systemReady"));
        assertTrue(snapshot.messageKeys().contains(StatusSnapshot.MODE_LINE_KEY));
        assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.debugOff"));
        assertEquals("aimbientmusic.status.yield.toggleOn", snapshot.yieldToggleKey());
        assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.yield.none"));
    }

    @Test
    @DisplayName("Player toggle off shows the existing disabled status line")
    void playerDisabledShowsDisabledStatusLine() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC)).thenReturn(true);
        when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(false);
        when(config.getConfig(org.mockito.ArgumentMatchers.argThat(
                path -> path != null && "music_system.player_settings.enabled".equals(path.getPath()))))
                .thenReturn(Boolean.FALSE);

        StatusSnapshot snapshot = StatusSnapshot.read(config, true, false, false);

        assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.disabled"));
        assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.systemReady"));
    }

    @Test
    @DisplayName("Empty-tracks fallback summary says vanilla music is left running")
    void fallbackSummarySaysVanillaMusicLeftRunning() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC)).thenReturn(true);
        when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(false);

        StatusSnapshot snapshot = StatusSnapshot.read(
                config, true, false, false, "Mode: Hosted (offline — vanilla music active)", false);

        assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.vanillaKept"));
        assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.yield.noneLeftRunning"),
                "fallback summary must say vanilla music is left running");
        assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.yield.none"),
                "fallback summary must not say vanilla music is stopped");
        assertEquals(4, snapshot.messageKeys().size());
    }

    @Test
    @DisplayName("Hourly cap adds one status line and keeps the existing four")
    void hourlyCapAddsStatusLine() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC)).thenReturn(true);
        when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(false);

        StatusSnapshot snapshot = StatusSnapshot.read(
                config, true, false, false, "Mode: BYOK (Stability)", true, true, false);

        assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.byokHourlyCap"));
        assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.byokPaused"));
        assertEquals(5, snapshot.messageKeys().size());
        assertTrue(snapshot.messageKeys().size() <= StatusScreenLayout.MAX_STATUS_MESSAGES);
        assertTrue(StatusScreenLayout.doneBottom(snapshot.messageKeys().size())
                <= StatusScreenLayout.COMPACT_VIEWPORT_HEIGHT);
    }

    @Test
    @DisplayName("Failure breaker adds one paused status line and keeps the existing four")
    void failureBreakerAddsPausedStatusLine() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC)).thenReturn(true);
        when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(false);

        StatusSnapshot snapshot = StatusSnapshot.read(
                config, true, false, false, "Mode: BYOK (Stability)", true, false, true);

        assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.byokPaused"));
        assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.byokHourlyCap"));
        assertEquals(5, snapshot.messageKeys().size());
        assertTrue(StatusScreenLayout.doneBottom(snapshot.messageKeys().size())
                <= StatusScreenLayout.COMPACT_VIEWPORT_HEIGHT);
    }

    @Test
    @DisplayName("When both flags are set, the paused line wins so the compact viewport still fits")
    void pausedLineWinsWhenCapAndBreakerAreBothSet() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC)).thenReturn(true);
        when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(false);

        StatusSnapshot snapshot = StatusSnapshot.read(
                config, true, false, false, "Mode: BYOK (Stability)", true, true, true);

        assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.byokPaused"));
        assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.byokHourlyCap"));
        assertEquals(5, snapshot.messageKeys().size());
        assertTrue(snapshot.messageKeys().size() <= StatusScreenLayout.MAX_STATUS_MESSAGES);
    }

    @Test
    @DisplayName("Hosted rate limit adds one status line and keeps the existing four")
    void hostedRateLimitAddsStatusLine() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC)).thenReturn(true);
        when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(false);

        StatusSnapshot snapshot = StatusSnapshot.read(
                config, true, false, false, "Mode: Hosted (Library Pass)", true,
                false, false, true, false);

        assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.hostedRateLimited"));
        assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.hostedSpendCap"));
        assertEquals(5, snapshot.messageKeys().size());
        assertTrue(snapshot.messageKeys().size() <= StatusScreenLayout.MAX_STATUS_MESSAGES);
        assertTrue(StatusScreenLayout.doneBottom(snapshot.messageKeys().size())
                <= StatusScreenLayout.COMPACT_VIEWPORT_HEIGHT);
    }

    @Test
    @DisplayName("Hosted spend cap adds one status line and keeps the existing four")
    void hostedSpendCapAddsStatusLine() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC)).thenReturn(true);
        when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(false);

        StatusSnapshot snapshot = StatusSnapshot.read(
                config, true, false, false, "Mode: Hosted (Library Pass)", true,
                false, false, false, true);

        assertTrue(snapshot.messageKeys().contains("aimbientmusic.status.hostedSpendCap"));
        assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.hostedRateLimited"));
        assertEquals(5, snapshot.messageKeys().size());
        assertTrue(StatusScreenLayout.doneBottom(snapshot.messageKeys().size())
                <= StatusScreenLayout.COMPACT_VIEWPORT_HEIGHT);
    }
}
