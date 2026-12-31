package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.ConnectionMode;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.configuration.StatusModeLine;
import com.kerkfleet.aimbientmusic.contract.v1.AccountTier;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedAccountSnapshot;

/**
 * Spec DW-20: compact mode line replaces the debug-logging row.
 */
class StatusScreenModeLineTest {

    @Test
    @DisplayName("Mode line shows the spec text for each mode and state")
    void modeLineShowsCorrectTextPerModeAndState() {
        assertEquals("Mode: Hosted (Creator-Funded Catalog)", StatusModeLine.format(
                ConnectionMode.HOSTED, HostedAccountSnapshot.unauthenticated(),
                false, false, true, false));
        assertEquals("Mode: Hosted (Library Pass)", StatusModeLine.format(
                ConnectionMode.HOSTED,
                new HostedAccountSnapshot(
                        true, false, AccountTier.LIBRARY_PASS, true, 4, "https://example.invalid/c", "", false),
                false, false, true, false));
        assertEquals("Mode: Hosted (offline — local/free-pack tracks)", StatusModeLine.format(
                ConnectionMode.HOSTED, HostedAccountSnapshot.unauthenticated(),
                false, true, true, false));
        assertEquals("Mode: BYOK (Stability)", StatusModeLine.format(
                ConnectionMode.BYOK_STABILITY, null, false, false, true, false));
        assertEquals("Mode: BYOK (Stability key missing)", StatusModeLine.format(
                ConnectionMode.BYOK_STABILITY, null, true, false, true, false));
        assertEquals("Mode: Local Only", StatusModeLine.format(
                ConnectionMode.LOCAL_ONLY, null, false, false, true, false));
        assertEquals("Mode: Local Only (no tracks — vanilla music active)", StatusModeLine.format(
                ConnectionMode.LOCAL_ONLY, null, false, false, false, false));
        assertEquals("Mode: Hosted (Library Pass) (generation unavailable)", StatusModeLine.format(
                ConnectionMode.HOSTED,
                new HostedAccountSnapshot(
                        true, false, AccountTier.LIBRARY_PASS, false, 0, null, "", false),
                false, false, true, true));
    }

    @Test
    @DisplayName("Mode line replaces debug logging and keeps at most four status lines")
    void modeLineReplacesDebugAndKeepsFourLines() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC)).thenReturn(true);
        when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(true);

        StatusSnapshot snapshot = StatusSnapshot.read(
                config, true, false, false, "Mode: Hosted (Creator-Funded Catalog)");

        assertEquals(4, snapshot.messageKeys().size());
        assertTrue(snapshot.messageKeys().size() <= StatusScreenLayout.MAX_STATUS_MESSAGES);
        assertTrue(snapshot.messageKeys().contains(StatusSnapshot.MODE_LINE_KEY));
        assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.debugOn"));
        assertFalse(snapshot.messageKeys().contains("aimbientmusic.status.debugOff"));
        assertEquals("Mode: Hosted (Creator-Funded Catalog)", snapshot.modeLine());
        assertEquals(6, StatusScreenLayout.BUTTON_COUNT);
        assertTrue(StatusScreenLayout.doneBottom(snapshot.messageKeys().size())
                <= StatusScreenLayout.COMPACT_VIEWPORT_HEIGHT);
    }

    @Test
    @DisplayName("Status screen has no mode cycle button and keeps the saved generation frequency label")
    void noModeCycleButtonAndSavedGenerationFrequency() throws Exception {
        String screen = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AimbientStatusScreen.java"));
        assertFalse(screen.contains("cycleMode"));
        assertFalse(screen.contains("connection.mode"));
        assertTrue(screen.contains("generationFrequencyLabel"));
        assertTrue(screen.contains("playerSettings.generationFrequency()"));
        assertEquals(6, StatusScreenLayout.BUTTON_COUNT);
    }
}
