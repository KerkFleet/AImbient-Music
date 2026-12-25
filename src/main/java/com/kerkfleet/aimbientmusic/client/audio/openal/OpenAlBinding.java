package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.nio.ShortBuffer;

/**
 * Thin OpenAL facade so tests can run without an audio device.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface OpenAlBinding {

    int FORMAT_MONO16 = 0x1101;
    int FORMAT_STEREO16 = 0x1103;
    int SOURCE_STATE = 0x1010;
    int PLAYING = 0x1012;
    int PAUSED = 0x1013;
    int STOPPED = 0x1014;
    int BUFFERS_PROCESSED = 0x1016;
    int BUFFERS_QUEUED = 0x1015;
    int GAIN = 0x100A;

    /**
     * Returns whether an OpenAL context is usable.
     *
     * @return true when sources can be created
     */
    boolean isAvailable();

    /**
     * Creates one source owned by this mod.
     *
     * @return source id
     */
    int genSource();

    /**
     * Creates one buffer owned by this mod.
     *
     * @return buffer id
     */
    int genBuffer();

    /**
     * Uploads PCM into {@code buffer}.
     *
     * @param buffer     buffer id
     * @param format     mono or stereo 16-bit
     * @param pcm        interleaved samples
     * @param sampleRate Hertz
     */
    void bufferData(int buffer, int format, ShortBuffer pcm, int sampleRate);

    /**
     * Queues {@code buffer} on {@code source}.
     *
     * @param source source id
     * @param buffer buffer id
     */
    void sourceQueueBuffers(int source, int buffer);

    /**
     * Unqueues one processed buffer.
     *
     * @param source source id
     * @return unqueued buffer id
     */
    int sourceUnqueueBuffers(int source);

    /**
     * Starts or resumes {@code source}.
     *
     * @param source source id
     */
    void sourcePlay(int source);

    /**
     * Pauses {@code source}.
     *
     * @param source source id
     */
    void sourcePause(int source);

    /**
     * Stops {@code source}.
     *
     * @param source source id
     */
    void sourceStop(int source);

    /**
     * Returns whether {@code source} is a live OpenAL source name.
     *
     * @param source source id
     * @return true when stop and delete are valid for {@code source}
     */
    boolean isSource(int source);

    /**
     * Sets source gain.
     *
     * @param source source id
     * @param gain   linear gain
     */
    void sourceGain(int source, float gain);

    /**
     * Reads an integer source property.
     *
     * @param source source id
     * @param param  OpenAL parameter
     * @return value
     */
    int getSourcei(int source, int param);

    /**
     * Deletes a source this mod created.
     *
     * @param source source id
     */
    void deleteSource(int source);

    /**
     * Deletes a buffer this mod created.
     *
     * @param buffer buffer id
     */
    void deleteBuffer(int buffer);
}
