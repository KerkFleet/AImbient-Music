package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Spec 2 DW-1: chunked Vorbis decode of tiny synthetic fixtures.
 */
class VorbisStreamDecoderTest {

    @Test
    @DisplayName("Stereo 44.1 kHz fixture decodes in chunks to the stream sample count")
    void stereoFixtureDecodesInChunks() throws Exception {
        assertChunkedDecode(PlaybackHarness.fixturePath("tiny-stereo-44100.ogg"), 2, 44100, 400L);
    }

    @Test
    @DisplayName("Mono 48 kHz fixture decodes in chunks to the stream sample count")
    void monoFixtureDecodesInChunks() throws Exception {
        assertChunkedDecode(PlaybackHarness.fixturePath("tiny-mono-48000.ogg"), 1, 48000, 350L);
    }

    private static void assertChunkedDecode(Path file, int channels, int sampleRate, long expectedDuration)
            throws Exception {
        try (VorbisStreamDecoder decoder = new VorbisStreamDecoder()) {
            decoder.open(file);
            assertEquals(channels, decoder.channels());
            assertEquals(sampleRate, decoder.sampleRate());
            int totalFrames = decoder.totalFrames();
            assertTrue(totalFrames > 0);
            assertEquals(expectedDuration, decoder.durationMillis(), 30L);

            int chunkFrames = Math.max(1, sampleRate / 20);
            int decodedFrames = 0;
            int chunks = 0;
            int maxChunk = 0;
            short[] pcm;
            while ((pcm = decoder.decodeFrames(chunkFrames)).length > 0) {
                int frames = pcm.length / channels;
                decodedFrames += frames;
                maxChunk = Math.max(maxChunk, frames);
                chunks++;
            }

            assertEquals(totalFrames, decodedFrames);
            assertEquals(totalFrames * channels, decodedFrames * channels);
            assertTrue(chunks > 1, "decoder must stream in more than one chunk");
            assertTrue(maxChunk < totalFrames, "decoder must not load the whole file in one chunk");
        }
    }
}
