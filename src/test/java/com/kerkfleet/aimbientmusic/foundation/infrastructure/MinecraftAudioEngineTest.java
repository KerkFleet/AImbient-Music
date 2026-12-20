package com.kerkfleet.aimbientmusic.foundation.infrastructure;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.StoredAudioTrack;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.AudioEngine.PlaybackState;

/**
 * Tests that mixer and missing-file failures do not escape the engine.
 *
 * @author KerkFleet
 */
class MinecraftAudioEngineTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Should log a missing file and keep running")
    void missingFileDoesNotCrash() {
        MinecraftAudioEngine engine = new MinecraftAudioEngine();
        IAudioTrack missing = StoredAudioTrack.builder("gone", tempDir.resolve("nope.wav").toString())
                .withFormat("wav")
                .build();

        assertDoesNotThrow(() -> {
            engine.play(missing, 1.5f, false).join();
            assertEquals(PlaybackState.ERROR, engine.getPlaybackState());
            assertFalse(engine.isPlaying());
            engine.fadeIn(missing, 20L, 0.4f).join();
            engine.pause().join();
            engine.resume().join();
            engine.setVolume(-1.0f).join();
            engine.fadeOut(10L).join();
            engine.crossfade(missing, 10L, 0.3f).join();
            engine.preload(missing).join();
            engine.unload(missing);
            engine.play(null, 1.0f, false).join();
            engine.stop().join();
            engine.shutdown();
            engine.shutdown();
        });

        assertFalse(engine.isPlaying());
        assertFalse(engine.isPaused());
        assertTrue(engine.getCurrentTrack().isEmpty());
        assertEquals("wav", engine.getSupportedFormats()[0]);
    }

    @Test
    @DisplayName("Should survive a real wav when the mixer is missing")
    void realWavDoesNotCrash() throws Exception {
        MinecraftAudioEngine engine = new MinecraftAudioEngine();
        byte[] wav = new LocalFixtureServerConnector().generateTrack(null, 1).join();
        Path file = tempDir.resolve("tone.wav");
        Files.write(file, wav);
        IAudioTrack track = StoredAudioTrack.builder("tone", file.toString())
                .withFormat("wav")
                .withDurationMillis(1000L)
                .build();

        assertDoesNotThrow(() -> {
            engine.fadeIn(track, 10L, 0.5f).join();
            engine.getCurrentPosition();
            assertTrue(engine.getCurrentVolume() >= 0.0f);
            assertFalse(engine.isFading());
            engine.stop().join();
            engine.shutdown();
        });
        assertFalse(engine.isPlaying());
    }
}
