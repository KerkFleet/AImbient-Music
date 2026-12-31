package com.kerkfleet.aimbientmusic.client.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.client.audio.MusicSourceControl;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;
import com.kerkfleet.aimbientmusic.configuration.LogCapture;

/**
 * World join must keep suppress-on-join logging and must not emit a vanilla
 * hand-back unless ownership is actually released.
 */
class JoinVanillaMusicLogRegressionTest {

    @Test
    @DisplayName("World join logs no vanilla hand-back immediately after suppress while AImbient owns music")
    void worldJoinLogsNoVanillaHandBackWhileOwningMusic() {
        RecordingControl control = new RecordingControl();
        ClientMusicShell shell = new ClientMusicShell(modId -> false, new YieldPreference());
        try (LogCapture logs = LogCapture.attach(AImbientMusic.class)) {
            shell.acceptClientTick(true, true, 20L, true, false, control, () -> {
            });
            assertFalse(shell.ownsMusic(), "library not ready yet must not claim ownership");

            shell.acceptClientTick(true, true, 21L, true, true, control, () -> {
            });
            assertTrue(shell.ownsMusic(), "AImbient must own music after join once the system is ready");
            assertEquals(1, control.stops, "suppress-on-join must still stop vanilla MusicManager once");

            String captured = logs.joined();
            assertTrue(captured.contains("Suppressing vanilla"), captured);
            assertFalse(captured.contains("Handing vanilla music back"),
                    "join must not log a vanilla hand-back while AImbient owns music: " + captured);
        }
    }

    @Test
    @DisplayName("Vanilla hand-back is logged only when ownership is actually released")
    void handBackLogsOnlyWhenOwnershipIsReleased() {
        RecordingControl control = new RecordingControl();
        ClientMusicShell shell = new ClientMusicShell(modId -> false, new YieldPreference());
        try (LogCapture logs = LogCapture.attach(AImbientMusic.class)) {
            shell.acceptClientTick(true, true, 20L, true, true, false, control, () -> {
            });
            assertTrue(shell.ownsMusic());
            assertFalse(logs.joined().contains("Handing vanilla music back"), logs.joined());

            shell.acceptClientTick(true, true, 21L, true, true, true, control, () -> {
            });
            assertFalse(shell.ownsMusic());
            assertTrue(logs.joined().contains("Handing vanilla music back"),
                    "mute after ownership must still log the vanilla hand-back: " + logs.joined());
        }
    }

    private static final class RecordingControl implements MusicSourceControl {
        private int stops;

        @Override
        public void stopMusic() {
            stops++;
        }
    }
}
