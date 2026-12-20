package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Streaming Vorbis decoder. Implementations must not load the whole file.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface VorbisDecoder extends AutoCloseable {

    /**
     * Opens {@code file} for chunked decode.
     *
     * @param file ogg path
     * @return open decoder
     * @throws IOException when the file is missing, empty, truncated, or not Vorbis
     */
    VorbisDecoder open(Path file) throws IOException;

    /**
     * Channel count of the open stream.
     *
     * @return 1 or 2
     */
    int channels();

    /**
     * Sample rate of the open stream.
     *
     * @return Hertz
     */
    int sampleRate();

    /**
     * Total PCM frames in the stream, or {@code -1} when unknown.
     *
     * @return frame count
     */
    int totalFrames();

    /**
     * Duration in milliseconds derived from frames and sample rate.
     *
     * @return duration
     */
    long durationMillis();

    /**
     * Decodes up to {@code maxFrames} interleaved 16-bit frames.
     *
     * @param maxFrames maximum frames to decode
     * @return interleaved PCM, empty at end of stream
     * @throws IOException when the stream is truncated or unreadable
     */
    short[] decodeFrames(int maxFrames) throws IOException;

    /**
     * Seeks to the start of the stream for looping.
     *
     * @throws IOException when seek fails
     */
    void seekStart() throws IOException;

    /**
     * Frames decoded since the last seek or open.
     *
     * @return decoded frames
     */
    int framesDecoded();

    @Override
    void close();
}
