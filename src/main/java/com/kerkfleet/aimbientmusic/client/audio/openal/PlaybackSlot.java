package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import com.kerkfleet.aimbientmusic.library.WavLoudnessTrim;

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
    private Path trackFile;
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
    private short[] pending = new short[0];
    private int pendingSamples;
    private boolean passEnded;
    private boolean leadingPrepared;
    private int loopPeriodFrames;
    private int wrapGuard;
    private int passFrames;
    private int completedLoops;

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

    boolean matchesFile(Path file) {
        if (file == null || trackFile == null) {
            return false;
        }
        return trackFile.toAbsolutePath().normalize().equals(file.toAbsolutePath().normalize());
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

    int completedLoops() {
        return completedLoops;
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
        if (looping && loopPeriodFrames > 0) {
            frames = frames % loopPeriodFrames;
        } else if (looping && decoder != null && decoder.totalFrames() > 0) {
            frames = frames % decoder.totalFrames();
        }
        return (frames * 1000L) / sampleRate;
    }

    void prepare(String nextTrackId, VorbisDecoder nextDecoder, boolean loop, float trim)
            throws IOException {
        prepare(nextTrackId, nextDecoder, loop, trim, null);
    }

    void prepare(String nextTrackId, VorbisDecoder nextDecoder, boolean loop, float trim, Path file)
            throws IOException {
        release();
        if (source != 0) {
            throw new IOException("OpenAL source is still held");
        }
        this.trackId = nextTrackId;
        this.trackFile = file;
        this.decoder = nextDecoder;
        this.looping = loop;
        this.channels = nextDecoder.channels();
        this.sampleRate = nextDecoder.sampleRate();
        this.decoderEnded = false;
        this.decodeFailed = false;
        this.started = false;
        this.framesPlayed = 0L;
        this.completedLoops = 0;
        this.fadeGain = 0.0f;
        resetLoopState();
        setTrimGain(trim);
        this.source = al.genSource();
        this.buffers = new int[buffersPerSlot];
        for (int i = 0; i < buffersPerSlot; i++) {
            buffers[i] = al.genBuffer();
            freeBuffers.addLast(buffers[i]);
        }
        this.occupied = true;
        prebuffer();
        if (!hasQueuedAudio() && decoderEnded) {
            throw new IOException("Vorbis stream produced no playable buffers");
        }
    }

    /**
     * Decodes and queues the first streaming buffers on the audio thread.
     * Callers start the source only after this has queued playable audio.
     *
     * @throws IOException when the first decode fails
     */
    void prebuffer() throws IOException {
        if (!occupied || started) {
            return;
        }
        fillFreeBuffers();
    }

    void startSource() {
        if (!occupied || started) {
            return;
        }
        if (!hasQueuedAudio()) {
            try {
                prebuffer();
            } catch (IOException ex) {
                decodeFailed = true;
                decoderEnded = true;
                return;
            }
        }
        if (!hasQueuedAudio()) {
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
        trackFile = null;
        framesPlayed = 0L;
        completedLoops = 0;
        fadeGain = 1.0f;
        trimGain = 1.0f;
        resetLoopState();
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
        if (looping || pendingSamples > 0 || leadingPrepared || passEnded) {
            return nextLoopedPcm(framesPerBuffer);
        }
        short[] pcm = decoder.decodeFrames(framesPerBuffer);
        if (pcm.length > 0) {
            WavLoudnessTrim.applyBoost(pcm, trimGain);
            return pcm;
        }
        decoderEnded = true;
        return new short[0];
    }

    private short[] nextLoopedPcm(int framesWanted) throws IOException {
        fillPending(framesWanted);
        int available = pendingFrames();
        if (available <= 0) {
            decoderEnded = true;
            return new short[0];
        }
        return takePendingFrames(Math.min(framesWanted, available));
    }

    private void fillPending(int framesWanted) throws IOException {
        if (!leadingPrepared) {
            prepareLeading();
        }
        int guard = 0;
        while (guard < 10_000) {
            guard++;
            if (passEnded) {
                if (!finishPass()) {
                    break;
                }
                continue;
            }
            if (pendingFrames() >= framesWanted + lookaheadFrames()) {
                break;
            }
            VorbisDecoder current = decoder;
            if (current == null) {
                decoderEnded = true;
                break;
            }
            short[] pcm = current.decodeFrames(Math.max(framesWanted, 1));
            if (pcm.length == 0) {
                passEnded = true;
                continue;
            }
            WavLoudnessTrim.applyBoost(pcm, trimGain);
            appendPending(pcm);
            passFrames += pcm.length / Math.max(1, channels);
        }
        if (guard >= 10_000) {
            looping = false;
            passEnded = true;
        }
    }

    private boolean finishPass() throws IOException {
        trimPendingTrailingSilence();
        if (looping && wrapLoop()) {
            wrapGuard = 0;
            completedLoops++;
            return true;
        }
        return false;
    }

    private int lookaheadFrames() {
        if (!looping || decoder == null || passEnded) {
            return 0;
        }
        return LoopCrossfade.lookaheadFrames(sampleRate, decoder.totalFrames());
    }

    private void prepareLeading() throws IOException {
        leadingPrepared = true;
        if (!looping || decoder == null) {
            return;
        }
        skipLeadingSilence();
    }

    private void skipLeadingSilence() throws IOException {
        VorbisDecoder current = decoder;
        if (current == null) {
            return;
        }
        int cap = LoopCrossfade.trimCapFrames(sampleRate, current.totalFrames());
        int skipped = 0;
        while (skipped < cap) {
            int want = Math.min(1024, cap - skipped);
            short[] pcm = current.decodeFrames(want);
            if (pcm.length == 0) {
                if (pendingFrames() == 0 && skipped > 0) {
                    current.seekStart();
                }
                return;
            }
            int frames = pcm.length / Math.max(1, channels);
            int silent = LoopCrossfade.leadingSilentFrames(pcm, channels, frames);
            skipped += silent;
            if (silent < frames) {
                int start = silent * channels;
                short[] rest = new short[pcm.length - start];
                System.arraycopy(pcm, start, rest, 0, rest.length);
                WavLoudnessTrim.applyBoost(rest, trimGain);
                appendPending(rest);
                passFrames += rest.length / Math.max(1, channels);
                return;
            }
        }
    }

    private void trimPendingTrailingSilence() {
        if (!looping || pendingSamples <= 0 || decoder == null) {
            return;
        }
        int cap = LoopCrossfade.trimCapFrames(sampleRate, decoder.totalFrames());
        int silent = LoopCrossfade.trailingSilentFrames(pending, pendingSamples, channels, cap);
        int pendingFrameCount = pendingFrames();
        if (silent <= 0) {
            return;
        }
        if (silent >= pendingFrameCount) {
            silent = Math.max(0, pendingFrameCount - 1);
        }
        pendingSamples -= silent * Math.max(1, channels);
        passFrames = Math.max(0, passFrames - silent);
    }

    private boolean wrapLoop() throws IOException {
        wrapGuard++;
        if (wrapGuard > 2 || decoder == null) {
            looping = false;
            return false;
        }
        int playable = Math.min(passFrames, pendingFrames());
        int crossfade = LoopCrossfade.crossfadeFrames(sampleRate, playable);
        short[] tail = takePendingTail(crossfade);
        int olderFrames = Math.max(0, pendingFrames() - passFrames);
        short[] older = takePendingFrames(olderFrames);
        short[] body = takePendingFrames(pendingFrames());
        decoder.seekStart();
        leadingPrepared = false;
        passEnded = false;
        passFrames = 0;
        prepareLeading();
        short[] head = readHeadFrames(crossfade);
        if (head.length == 0 && pendingFrames() == 0) {
            looping = false;
            passEnded = true;
            appendPending(older);
            appendPending(body);
            restoreTail(tail);
            passFrames = body.length / Math.max(1, channels) + tail.length / Math.max(1, channels);
            return false;
        }
        if (crossfade <= 0) {
            short[] headStart = takePendingFrames(pendingFrames());
            appendPending(older);
            appendPending(body);
            restoreTail(tail);
            appendPending(headStart);
            loopPeriodFrames = Math.max(1, playable);
            passFrames = headStart.length / Math.max(1, channels);
            return pendingFrames() > 0 || !passEnded;
        }
        appendPending(older);
        appendPending(body);
        short[] mixed = LoopCrossfade.mixEqualPower(tail, head, Math.max(1, channels));
        if (mixed.length > 0) {
            appendPending(mixed);
        } else if (head.length > 0) {
            appendPending(head);
        } else if (tail.length > 0) {
            appendPending(tail);
        }
        int leftoverHead = (head.length / Math.max(1, channels)) - (mixed.length / Math.max(1, channels));
        if (leftoverHead > 0) {
            int mixedSamples = mixed.length;
            short[] rest = new short[head.length - mixedSamples];
            System.arraycopy(head, mixedSamples, rest, 0, rest.length);
            appendPending(rest);
        }
        int mixedFrames = mixed.length / Math.max(1, channels);
        int period = Math.max(1, playable - mixedFrames);
        loopPeriodFrames = period;
        passFrames = mixedFrames + leftoverHead;
        return pendingFrames() > 0 || !passEnded;
    }

    private short[] readHeadFrames(int frames) throws IOException {
        if (frames <= 0) {
            return new short[0];
        }
        int needed = frames;
        short[] collected = new short[0];
        int collectedSamples = 0;
        if (pendingFrames() > 0) {
            int take = Math.min(needed, pendingFrames());
            short[] fromPending = takePendingFrames(take);
            collected = fromPending;
            collectedSamples = fromPending.length;
            needed -= take;
        }
        while (needed > 0) {
            VorbisDecoder current = decoder;
            if (current == null) {
                passEnded = true;
                break;
            }
            short[] pcm = current.decodeFrames(needed);
            if (pcm.length == 0) {
                passEnded = true;
                break;
            }
            WavLoudnessTrim.applyBoost(pcm, trimGain);
            passFrames += pcm.length / Math.max(1, channels);
            short[] next = new short[collectedSamples + pcm.length];
            System.arraycopy(collected, 0, next, 0, collectedSamples);
            System.arraycopy(pcm, 0, next, collectedSamples, pcm.length);
            collected = next;
            collectedSamples = next.length;
            needed -= pcm.length / Math.max(1, channels);
        }
        return collected;
    }

    private short[] takePendingTail(int frames) {
        if (frames <= 0 || pendingFrames() <= 0) {
            return new short[0];
        }
        int take = Math.min(frames, pendingFrames());
        int takeSamples = take * Math.max(1, channels);
        int start = pendingSamples - takeSamples;
        short[] tail = new short[takeSamples];
        System.arraycopy(pending, start, tail, 0, takeSamples);
        pendingSamples = start;
        passFrames = Math.max(0, passFrames - take);
        return tail;
    }

    private void restoreTail(short[] tail) {
        if (tail != null && tail.length > 0) {
            appendPending(tail);
        }
    }

    private void appendPending(short[] pcm) {
        if (pcm == null || pcm.length == 0) {
            return;
        }
        int needed = pendingSamples + pcm.length;
        if (needed > pending.length) {
            int grown = Math.max(needed, Math.max(16, pending.length * 2));
            short[] next = new short[grown];
            System.arraycopy(pending, 0, next, 0, pendingSamples);
            pending = next;
        }
        System.arraycopy(pcm, 0, pending, pendingSamples, pcm.length);
        pendingSamples += pcm.length;
    }

    private short[] takePendingFrames(int frames) {
        int takeSamples = Math.min(pendingSamples, frames * Math.max(1, channels));
        short[] out = new short[takeSamples];
        System.arraycopy(pending, 0, out, 0, takeSamples);
        int remain = pendingSamples - takeSamples;
        if (remain > 0) {
            System.arraycopy(pending, takeSamples, pending, 0, remain);
        }
        pendingSamples = remain;
        int takenFrames = takeSamples / Math.max(1, channels);
        int older = Math.max(0, pendingFrames() + takenFrames - passFrames);
        if (takenFrames > older) {
            passFrames = Math.max(0, passFrames - (takenFrames - older));
        }
        return out;
    }

    private int pendingFrames() {
        return pendingSamples / Math.max(1, channels);
    }

    private void resetLoopState() {
        pending = new short[0];
        pendingSamples = 0;
        passEnded = false;
        leadingPrepared = false;
        loopPeriodFrames = 0;
        wrapGuard = 0;
        passFrames = 0;
    }
}
