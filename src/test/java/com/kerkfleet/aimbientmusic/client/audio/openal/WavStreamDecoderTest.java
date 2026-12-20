package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.library.SyntheticWav;

/**
 * Approved plan: chunked PCM WAV decode, duration, and loop seek.
 */
class WavStreamDecoderTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Stereo 16-bit WAV decodes in chunks to the stream sample count")
    void stereoWavDecodesInChunks() throws Exception {
        Path file = tempDir.resolve("stereo.wav");
        Files.write(file, SyntheticWav.stereoBytes(400L, 44_100));
        try (WavStreamDecoder decoder = new WavStreamDecoder()) {
            decoder.open(file);
            assertEquals(2, decoder.channels());
            assertEquals(44_100, decoder.sampleRate());
            int totalFrames = decoder.totalFrames();
            assertTrue(totalFrames > 0);
            assertEquals(400L, decoder.durationMillis(), 5L);

            int chunkFrames = Math.max(1, decoder.sampleRate() / 20);
            int decodedFrames = 0;
            int chunks = 0;
            int maxChunk = 0;
            short[] pcm;
            while ((pcm = decoder.decodeFrames(chunkFrames)).length > 0) {
                int frames = pcm.length / decoder.channels();
                decodedFrames += frames;
                maxChunk = Math.max(maxChunk, frames);
                chunks++;
            }
            assertEquals(totalFrames, decodedFrames);
            assertTrue(chunks > 1, "decoder must stream in more than one chunk");
            assertTrue(maxChunk < totalFrames, "decoder must not load the whole file in one chunk");
        }
    }

    @Test
    @DisplayName("Loop seek restarts PCM from the first frame")
    void seekStartRestartsDecode() throws Exception {
        Path file = tempDir.resolve("loop.wav");
        Files.write(file, SyntheticWav.bytes(300L));
        try (WavStreamDecoder decoder = new WavStreamDecoder()) {
            decoder.open(file);
            short[] first = decoder.decodeFrames(32);
            assertTrue(first.length > 0);
            decoder.seekStart();
            assertEquals(0, decoder.framesDecoded());
            short[] again = decoder.decodeFrames(32);
            assertEquals(first.length, again.length);
            assertEquals(first[0], again[0]);
        }
    }

    @Test
    @DisplayName("Unsupported WAV encodings are rejected")
    void unsupportedEncodingIsRejected() throws Exception {
        Path file = tempDir.resolve("eight-bit.wav");
        Files.write(file, SyntheticWav.unsupportedEncodingBytes());
        try (WavStreamDecoder decoder = new WavStreamDecoder()) {
            assertThrows(Exception.class, () -> decoder.open(file));
        }
    }

    @Test
    @DisplayName("Ogg streaming still decodes after WAV support is added")
    void oggStreamingStillWorks() throws Exception {
        try (VorbisStreamDecoder decoder = new VorbisStreamDecoder()) {
            decoder.open(PlaybackHarness.fixturePath("tiny-stereo-44100.ogg"));
            assertEquals(2, decoder.channels());
            assertTrue(decoder.decodeFrames(64).length > 0);
        }
    }
}
