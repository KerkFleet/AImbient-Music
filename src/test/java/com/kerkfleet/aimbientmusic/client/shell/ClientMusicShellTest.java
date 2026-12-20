package com.kerkfleet.aimbientmusic.client.shell;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.audio.MusicSourceControl;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;

class ClientMusicShellTest {

    @Test
    @DisplayName("Another music mod present: still own vanilla suppression and tick the pipeline")
    void knownModStillStopsVanilla() {
        RecordingControl control = new RecordingControl();
        AtomicInteger ticks = new AtomicInteger();
        ClientMusicShell shell = shell(modId -> "ambientmusic".equals(modId), false);

        shell.acceptClientTick(true, true, 20L, true, true, control, ticks::incrementAndGet);

        assertEquals(1, control.stops);
        assertTrue(shell.ownsMusic());
        assertEquals(1, ticks.get());
    }

    @Test
    @DisplayName("No known music mod: stop vanilla MusicManager once when vanilla disable is on")
    void absentModStopsVanilla() {
        RecordingControl control = new RecordingControl();
        AtomicInteger ticks = new AtomicInteger();
        ClientMusicShell shell = shell(modId -> false, false);

        shell.acceptClientTick(true, true, 40L, true, true, control, ticks::incrementAndGet);
        shell.acceptClientTick(true, true, 41L, true, true, control, ticks::incrementAndGet);

        assertEquals(1, control.stops);
        assertTrue(shell.ownsMusic());
        assertEquals(1, ticks.get());
    }

    @Test
    @DisplayName("Player opted out of yielding, so a known mod does not keep the channel")
    void optOutClaimsChannel() {
        RecordingControl control = new RecordingControl();
        ClientMusicShell shell = shell(modId -> "musichud".equals(modId), true);

        shell.acceptClientTick(true, true, 20L, true, true, control, () -> {
        });

        assertEquals(1, control.stops);
        assertTrue(shell.ownsMusic());
    }

    @Test
    @DisplayName("Null player or level does not tick and does not throw")
    void nullPlayerSkipsPipeline() {
        RecordingControl control = new RecordingControl();
        AtomicInteger ticks = new AtomicInteger();
        ClientMusicShell shell = shell(modId -> false, false);

        assertDoesNotThrow(() -> shell.acceptClientTick(
                false, true, 20L, true, true, control, ticks::incrementAndGet));
        assertDoesNotThrow(() -> shell.acceptClientTick(
                true, false, 20L, true, true, control, ticks::incrementAndGet));

        assertEquals(0, ticks.get());
        assertEquals(0, control.stops);
        assertFalse(shell.ownsMusic());
    }

    @Test
    @DisplayName("Leaving the world releases ownership after this mod claimed it")
    void worldLeaveStopsAfterTheChannelWasStopped() {
        RecordingControl control = new RecordingControl();
        ClientMusicShell claimed = shell(modId -> false, false);
        claimed.acceptClientTick(true, true, 20L, true, true, control, () -> {
        });
        claimed.onSessionEnded(control);
        claimed.onSessionEnded(control);

        ClientMusicShell knownMod = shell(modId -> "musictriggers".equals(modId), false);
        knownMod.acceptClientTick(true, true, 20L, true, true, control, () -> {
        });
        knownMod.onSessionEnded(control);

        assertEquals(2, control.stops);
        assertFalse(claimed.ownsMusic());
        assertFalse(knownMod.ownsMusic());
    }

    @Test
    @DisplayName("A throwing sound system does not escape the tick or logout")
    void soundSystemFailureDoesNotCrash() {
        MusicSourceControl control = () -> {
            throw new IllegalStateException("mixer missing");
        };
        ClientMusicShell shell = shell(modId -> false, false);

        assertDoesNotThrow(() -> shell.acceptClientTick(true, true, 20L, true, true, control, () -> {
        }));
        assertDoesNotThrow(() -> shell.onSessionEnded(control));
        assertDoesNotThrow(() -> shell.acceptClientTick(false, false, 20L, true, true, null, () -> {
        }));
    }

    @Test
    @DisplayName("Pipeline does not run between seconds and still ticks when music is unclaimed")
    void pipelineCadence() {
        AtomicInteger ticks = new AtomicInteger();
        ClientMusicShell shell = shell(modId -> false, false);
        RecordingControl control = new RecordingControl();

        shell.acceptClientTick(true, true, 19L, false, true, control, ticks::incrementAndGet);
        assertEquals(1, ticks.get());
        for (int i = 0; i < 19; i++) {
            shell.acceptClientTick(true, true, 19L, false, true, control, ticks::incrementAndGet);
        }
        assertEquals(1, ticks.get());

        ClientMusicShell unreadied = shell(modId -> false, false);
        AtomicInteger unreadiedTicks = new AtomicInteger();
        for (int i = 0; i < 20; i++) {
            unreadied.acceptClientTick(
                    true, true, 20L, false, false, control, unreadiedTicks::incrementAndGet);
        }
        assertEquals(1, unreadiedTicks.get());
        assertFalse(unreadied.ownsMusic());
    }

    @Test
    @DisplayName("Paused ticks still fire at 1 Hz when gameTime is frozen")
    void pausedTicksFireAtOneHzWhenGameTimeFrozen() {
        AtomicInteger ticks = new AtomicInteger();
        ClientMusicShell shell = shell(modId -> false, false);
        RecordingControl control = new RecordingControl();
        long frozenOffSecond = 41L;
        long frozenOnSecond = 40L;

        for (int i = 0; i < 20; i++) {
            shell.acceptClientTick(true, true, frozenOffSecond, true, true, control, ticks::incrementAndGet);
        }
        assertEquals(1, ticks.get(), "frozen gameTime 41 must still produce one 1 Hz tick in 20 client ticks");

        for (int i = 0; i < 20; i++) {
            shell.acceptClientTick(true, true, frozenOffSecond, true, true, control, ticks::incrementAndGet);
        }
        assertEquals(2, ticks.get(), "a second paused second must produce exactly one more 1 Hz tick");

        ClientMusicShell burstShell = shell(modId -> false, false);
        AtomicInteger burstTicks = new AtomicInteger();
        for (int i = 0; i < 20; i++) {
            burstShell.acceptClientTick(
                    true, true, frozenOnSecond, true, true, control, burstTicks::incrementAndGet);
        }
        assertEquals(1, burstTicks.get(), "frozen gameTime 40 must not burst the pipeline at 20 Hz");
    }

    @Test
    @DisplayName("Mute and a disabled system hand vanilla music back")
    void muteAndDisabledHandBack() {
        RecordingControl control = new RecordingControl();
        ClientMusicShell shell = shell(modId -> false, false);

        shell.acceptClientTick(true, true, 20L, true, true, false, control, () -> {
        });
        assertTrue(shell.ownsMusic());
        assertEquals(1, control.stops);

        shell.acceptClientTick(true, true, 21L, true, true, true, control, () -> {
        });
        assertFalse(shell.ownsMusic());
        assertEquals(1, control.stops);

        shell.acceptClientTick(true, true, 22L, true, true, false, control, () -> {
        });
        assertTrue(shell.ownsMusic());
        assertEquals(2, control.stops);

        shell.acceptClientTick(true, true, 23L, true, false, false, control, () -> {
        });
        assertFalse(shell.ownsMusic());
        assertEquals(2, control.stops);
    }

    private static ClientMusicShell shell(com.kerkfleet.aimbientmusic.client.modpack.ModLoadedProbe probe,
            boolean optedOut) {
        YieldPreference preference = new YieldPreference();
        preference.setOptedOut(optedOut);
        return new ClientMusicShell(probe, preference);
    }

    private static final class RecordingControl implements MusicSourceControl {
        private int stops;

        @Override
        public void stopMusic() {
            stops++;
        }
    }
}
