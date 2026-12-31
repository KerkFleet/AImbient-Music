package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Counting OpenAL fake that advances queued buffers from a {@link FakeClock}.
 */
final class FakeOpenAlBinding implements OpenAlBinding {

    private final FakeClock clock;
    private final Set<Integer> liveSources = new HashSet<>();
    private final Set<Integer> liveBuffers = new HashSet<>();
    private final Map<Integer, Source> sources = new HashMap<>();
    private final Map<Integer, Buffer> buffers = new HashMap<>();
    private final List<short[]> uploadedPcm = new ArrayList<>();
    private final List<Integer> sourceStopCalls = new ArrayList<>();
    private final List<Integer> deleteSourceCalls = new ArrayList<>();
    private final List<Integer> invalidSourceStopCalls = new ArrayList<>();
    private final List<Integer> invalidDeleteSourceCalls = new ArrayList<>();
    private int nextId = 1;
    private boolean available = true;
    private boolean throwOnIsSource;
    private int queuedAtLastPlay;

    FakeOpenAlBinding(FakeClock clock) {
        this.clock = clock;
    }

    void setAvailable(boolean available) {
        this.available = available;
    }

    void setThrowOnIsSource(boolean throwOnIsSource) {
        this.throwOnIsSource = throwOnIsSource;
    }

    int createdSourceCount() {
        return liveSources.size();
    }

    List<Integer> liveSourceIds() {
        return new ArrayList<>(liveSources);
    }

    List<Integer> sourceStopCalls() {
        return List.copyOf(sourceStopCalls);
    }

    List<Integer> deleteSourceCalls() {
        return List.copyOf(deleteSourceCalls);
    }

    int sourceStopCount(int sourceId) {
        int count = 0;
        for (Integer stopped : sourceStopCalls) {
            if (stopped == sourceId) {
                count++;
            }
        }
        return count;
    }

    int deleteSourceCount(int sourceId) {
        int count = 0;
        for (Integer deleted : deleteSourceCalls) {
            if (deleted == sourceId) {
                count++;
            }
        }
        return count;
    }

    /**
     * Drops a live source name without going through playback release, so later
     * stop/delete calls see an invalid OpenAL name.
     *
     * @param sourceId source to invalidate
     */
    void invalidateSource(int sourceId) {
        liveSources.remove(sourceId);
        sources.remove(sourceId);
    }

    List<Integer> invalidSourceStopCalls() {
        return List.copyOf(invalidSourceStopCalls);
    }

    List<Integer> invalidDeleteSourceCalls() {
        return List.copyOf(invalidDeleteSourceCalls);
    }

    int createdBufferCount() {
        return liveBuffers.size();
    }

    boolean anySourcePaused() {
        for (Source source : sources.values()) {
            if (source.state == PAUSED) {
                return true;
            }
        }
        return false;
    }

    boolean anySourcePlaying() {
        for (Source source : sources.values()) {
            if (source.state == PLAYING) {
                return true;
            }
        }
        return false;
    }

    int queuedBufferCount() {
        int total = 0;
        for (Source source : sources.values()) {
            total += source.queued.size();
        }
        return total;
    }

    int queuedAtLastPlay() {
        return queuedAtLastPlay;
    }

    float sourceGain(int sourceId) {
        Source source = sources.get(sourceId);
        return source == null ? 0.0f : source.gain;
    }

    float maxGain() {
        float max = 0.0f;
        for (Source source : sources.values()) {
            max = Math.max(max, source.gain);
        }
        return max;
    }

    void clearUploadedPcm() {
        uploadedPcm.clear();
    }

    /**
     * Concatenated PCM uploaded through {@link #bufferData} since the last clear.
     *
     * @return interleaved 16-bit samples
     */
    short[] uploadedPcm() {
        int total = 0;
        for (short[] chunk : uploadedPcm) {
            total += chunk.length;
        }
        short[] all = new short[total];
        int offset = 0;
        for (short[] chunk : uploadedPcm) {
            System.arraycopy(chunk, 0, all, offset, chunk.length);
            offset += chunk.length;
        }
        return all;
    }

    @Override
    public boolean isAvailable() {
        return available;
    }

    @Override
    public int genSource() {
        int id = nextId++;
        liveSources.add(id);
        sources.put(id, new Source());
        return id;
    }

    @Override
    public int genBuffer() {
        int id = nextId++;
        liveBuffers.add(id);
        buffers.put(id, new Buffer());
        return id;
    }

    @Override
    public void bufferData(int buffer, int format, ShortBuffer pcm, int sampleRate) {
        Buffer target = buffers.get(buffer);
        if (target == null) {
            return;
        }
        int channels = format == FORMAT_MONO16 ? 1 : 2;
        ShortBuffer view = pcm.duplicate();
        short[] copy = new short[view.remaining()];
        view.get(copy);
        uploadedPcm.add(copy);
        target.frames = copy.length / channels;
        target.sampleRate = sampleRate;
    }

    @Override
    public void sourceQueueBuffers(int source, int buffer) {
        Source target = sources.get(source);
        if (target != null) {
            target.queued.addLast(buffer);
        }
    }

    @Override
    public int sourceUnqueueBuffers(int source) {
        Source target = sources.get(source);
        update(target);
        if (target == null || target.processed <= 0 || target.queued.isEmpty()) {
            return 0;
        }
        target.processed--;
        int bufferId = target.queued.removeFirst();
        Buffer buffer = buffers.get(bufferId);
        if (buffer != null) {
            target.unqueuedFrames += buffer.frames;
        }
        return bufferId;
    }

    @Override
    public void sourcePlay(int source) {
        Source target = sources.get(source);
        if (target == null) {
            return;
        }
        update(target);
        queuedAtLastPlay = target.queued.size();
        if (target.state != PLAYING) {
            target.playAnchorMillis = clock.millis();
            target.state = PLAYING;
        }
    }

    @Override
    public void sourcePause(int source) {
        Source target = sources.get(source);
        if (target == null) {
            return;
        }
        update(target);
        target.state = PAUSED;
    }

    @Override
    public boolean isSource(int source) {
        if (throwOnIsSource) {
            throw new IllegalStateException("isSource failed");
        }
        if (!available) {
            return false;
        }
        return source != 0 && liveSources.contains(source);
    }

    @Override
    public void sourceStop(int source) {
        sourceStopCalls.add(source);
        if (!isSource(source)) {
            invalidSourceStopCalls.add(source);
        }
        Source target = sources.get(source);
        if (target == null) {
            return;
        }
        update(target);
        target.state = STOPPED;
    }

    @Override
    public void sourceGain(int source, float gain) {
        Source target = sources.get(source);
        if (target != null) {
            target.gain = gain;
        }
    }

    @Override
    public int getSourcei(int source, int param) {
        Source target = sources.get(source);
        if (target == null) {
            return 0;
        }
        update(target);
        if (param == BUFFERS_PROCESSED) {
            return target.processed;
        }
        if (param == BUFFERS_QUEUED) {
            return target.queued.size();
        }
        if (param == SOURCE_STATE) {
            return target.state;
        }
        return 0;
    }

    @Override
    public void deleteSource(int source) {
        deleteSourceCalls.add(source);
        if (!isSource(source)) {
            invalidDeleteSourceCalls.add(source);
        }
        liveSources.remove(source);
        sources.remove(source);
    }

    @Override
    public void deleteBuffer(int buffer) {
        liveBuffers.remove(buffer);
        buffers.remove(buffer);
    }

    private void update(Source source) {
        if (source == null || source.state != PLAYING) {
            return;
        }
        long elapsed = Math.max(0L, clock.millis() - source.playAnchorMillis);
        source.playedFrames += framesFor(source, elapsed);
        source.playAnchorMillis = clock.millis();
        source.processed = 0;
        long remaining = source.playedFrames - source.unqueuedFrames;
        for (Integer bufferId : source.queued) {
            Buffer buffer = buffers.get(bufferId);
            int frames = buffer == null ? 0 : buffer.frames;
            if (remaining >= frames && frames > 0) {
                source.processed++;
                remaining -= frames;
            } else {
                break;
            }
        }
        if (source.queued.isEmpty()) {
            source.state = STOPPED;
        }
    }

    private long framesFor(Source source, long elapsedMillis) {
        int sampleRate = 44100;
        if (!source.queued.isEmpty()) {
            Buffer buffer = buffers.get(source.queued.peekFirst());
            if (buffer != null && buffer.sampleRate > 0) {
                sampleRate = buffer.sampleRate;
            }
        }
        return (elapsedMillis * sampleRate) / 1000L;
    }

    private static final class Source {
        private final Deque<Integer> queued = new ArrayDeque<>();
        private int processed;
        private int state = STOPPED;
        private float gain = 1.0f;
        private long playAnchorMillis;
        private long playedFrames;
        private long unqueuedFrames;
    }

    private static final class Buffer {
        private int frames;
        private int sampleRate = 44100;
    }
}
