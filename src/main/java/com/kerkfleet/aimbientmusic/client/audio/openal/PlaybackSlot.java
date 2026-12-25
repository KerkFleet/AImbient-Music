package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * One A/B OpenAL streaming slot: a source, a small buffer pool, and a decoder.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
final class PlaybackSlot {

    private final OpenAlBinding al;
    private final int buffersPerSlot;
    private final int bufferMillis;
    private final Deque<Integer> freeBuffers = new ArrayDeque<>();
    private final Map<Integer, Integer> bufferFrameCounts = new HashMap<>();

    private int source;
    private int[] buffers = new int[0];
    private VorbisDecoder decoder;
    private String trackId;
    private boolean looping;
    private boolean decoderEnded;
    private boolean started;
    private boolean occupied;
    private boolean decodeFailed;
    private float fadeGain = 1.0f;
    private float trimGain = 1.0f;
    private int channels;
    private int sampleRate;
    private long framesPlayed;

    PlaybackSlot(OpenAlBinding al, int buffersPerSlot, int bufferMillis) {
        this.al = al;
        this.buffersPerSlot = buffersPerSlot;
        this.bufferMillis = bufferMillis;
    }

    boolean occupied() {
        return occupied;
    }

    String trackId() {
        return trackId;
    }

    float fadeGain() {
        return fadeGain;
    }

    void setFadeGain(float fadeGain) {
        this.fadeGain = fadeGain;
    }

    float trimGain() {
        return trimGain;
    }

    void setTrimGain(float trimGain) {
        if (!Float.isFinite(trimGain) || trimGain < 0.0f) {
            this.trimGain = 1.0f;
            return;
        }
        this.trimGain = trimGain;
    }

    boolean looping() {
        return looping;
    }

    void setLooping(boolean looping) {
        this.looping = looping;
    }

    int source() {
        return source;
    }

    boolean started() {
        return started;
    }

    long positionMillis() {
        if (sampleRate <= 0) {
            return 0L;
        }
        long frames = framesPlayed;
        if (looping && decoder != null && decoder.totalFrames() > 0) {
            frames = frames % decoder.totalFrames();
        }
        return (frames * 1000L) / sampleRate;
    }

    void prepare(String nextTrackId, VorbisDecoder nextDecoder, boolean loop, float trim)
            throws IOException {
        release();
        if (source != 0) {
            throw new IOException("OpenAL source is still held");
        }
        this.trackId = nextTrackId;
        this.decoder = nextDecoder;
        this.looping = loop;
        this.channels = nextDecoder.channels();
        this.sampleRate = nextDecoder.sampleRate();
        this.decoderEnded = false;
        this.decodeFailed = false;
        this.started = false;
        this.framesPlayed = 0L;
        this.fadeGain = 0.0f;
        setTrimGain(trim);
        this.source = al.genSource();
        this.buffers = new int[buffersPerSlot];
        for (int i = 0; i < buffersPerSlot; i++) {
            buffers[i] = al.genBuffer();
            freeBuffers.addLast(buffers[i]);
        }
        this.occupied = true;
        fillFreeBuffers();
        if (!hasQueuedAudio() && decoderEnded) {
            throw new IOException("Vorbis stream produced no playable buffers");
        }
    }

    void startSource() {
        if (!occupied || started) {
            return;
        }
        al.sourcePlay(source);
        started = true;
    }

    void pause() {
        if (occupied && started) {
            al.sourcePause(source);
        }
    }

    void resume() {
        if (occupied && started) {
            al.sourcePlay(source);
        }
    }

    void applyGain(float gain) {
        if (occupied) {
            al.sourceGain(source, Math.max(0.0f, gain));
        }
    }

    /**
     * Unqueues processed buffers and refills them.
     *
     * @return true when this slot has finished its last pass
     * @throws IOException when decode fails
     */
    boolean pump() throws IOException {
        if (!occupied) {
            return false;
        }
        int processed = al.getSourcei(source, OpenAlBinding.BUFFERS_PROCESSED);
        while (processed > 0) {
            int buffer = al.sourceUnqueueBuffers(source);
            Integer frames = bufferFrameCounts.remove(buffer);
            framesPlayed += frames == null ? 0 : frames;
            freeBuffers.addLast(buffer);
            processed--;
        }
        try {
            fillFreeBuffers();
        } catch (IOException ex) {
            decodeFailed = true;
            decoderEnded = true;
            if (!hasQueuedAudio()) {
                throw ex;
            }
        }
        int queued = al.getSourcei(source, OpenAlBinding.BUFFERS_QUEUED);
        if (started && queued == 0 && decoderEnded && !looping) {
            if (decodeFailed) {
                throw new IOException("Vorbis stream failed after buffered audio");
            }
            return true;
        }
        if (started && queued > 0) {
            int state = al.getSourcei(source, OpenAlBinding.SOURCE_STATE);
            if (state == OpenAlBinding.STOPPED) {
                al.sourcePlay(source);
            }
        }
        return false;
    }

    boolean hasQueuedAudio() {
        return occupied && source != 0 && al.getSourcei(source, OpenAlBinding.BUFFERS_QUEUED) > 0;
    }

    void release() {
        releaseSource();
        if (source != 0) {
            return;
        }
        for (int buffer : buffers) {
            if (buffer != 0) {
                al.deleteBuffer(buffer);
            }
        }
        buffers = new int[0];
        freeBuffers.clear();
        bufferFrameCounts.clear();
        if (decoder != null) {
            decoder.close();
            decoder = null;
        }
        occupied = false;
        started = false;
        decoderEnded = false;
        decodeFailed = false;
        trackId = null;
        framesPlayed = 0L;
        fadeGain = 1.0f;
        trimGain = 1.0f;
    }

    /**
     * Stops and deletes the source only when OpenAL can confirm the name.
     * An unavailable context or a failed {@code isSource} check keeps the handle
     * so a later release can still stop and delete a live source.
     */
    private void releaseSource() {
        int releasing = source;
        if (releasing == 0) {
            return;
        }
        if (!al.isAvailable()) {
            return;
        }
        boolean live;
        try {
            live = al.isSource(releasing);
        } catch (RuntimeException ex) {
            return;
        }
        if (live) {
            al.sourceStop(releasing);
            int queued = al.getSourcei(releasing, OpenAlBinding.BUFFERS_QUEUED);
            while (queued > 0) {
                al.sourceUnqueueBuffers(releasing);
                queued--;
            }
            al.deleteSource(releasing);
        }
        source = 0;
    }

    private void fillFreeBuffers() throws IOException {
        while (!freeBuffers.isEmpty()) {
            short[] pcm = nextPcm();
            if (pcm.length == 0) {
                return;
            }
            int buffer = freeBuffers.removeFirst();
            int frames = pcm.length / Math.max(1, channels);
            ShortBuffer samples = ByteBuffer.allocateDirect(pcm.length * 2)
                    .order(ByteOrder.nativeOrder())
                    .asShortBuffer();
            samples.put(pcm).flip();
            int format = channels == 1 ? OpenAlBinding.FORMAT_MONO16 : OpenAlBinding.FORMAT_STEREO16;
            al.bufferData(buffer, format, samples, sampleRate);
            al.sourceQueueBuffers(source, buffer);
            bufferFrameCounts.put(buffer, frames);
        }
    }

    private short[] nextPcm() throws IOException {
        if (decoder == null) {
            decoderEnded = true;
            return new short[0];
        }
        int framesPerBuffer = Math.max(1, (sampleRate * bufferMillis) / 1000);
        short[] pcm = decoder.decodeFrames(framesPerBuffer);
        if (pcm.length > 0) {
            WavLoudnessTrim.applyBoost(pcm, trimGain);
            return pcm;
        }
        if (looping) {
            decoder.seekStart();
            pcm = decoder.decodeFrames(framesPerBuffer);
            if (pcm.length > 0) {
                WavLoudnessTrim.applyBoost(pcm, trimGain);
                return pcm;
            }
        }
        decoderEnded = true;
        return new short[0];
    }
}
