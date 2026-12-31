package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;
import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;
import com.kerkfleet.aimbientmusic.library.WavLoudnessTrim;

/**
 * Dist.CLIENT 2-slot OpenAL streaming implementation of {@link AudioPlaybackPort}.
 * Decode and OpenAL work run on one daemon streaming thread, never on the tick thread.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class OpenAlStreamingPlayback implements AudioPlaybackPort, AutoCloseable {

    private static final Logger LOGGER = LogManager.getLogger(OpenAlStreamingPlayback.class);

    private final OpenAlBinding al;
    private final VorbisDecoderFactory decoderFactory;
    private final VolumeSource volumeSource;
    private final PlaybackClock clock;
    private final StreamingSettings settings;
    private final PlaybackSlot slotA;
    private final PlaybackSlot slotB;
    private final ConcurrentLinkedQueue<Runnable> commands = new ConcurrentLinkedQueue<>();
    private final AtomicLong generation = new AtomicLong();
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicReference<PlaybackSnapshot> snapshot = new AtomicReference<>(
            new PlaybackSnapshot(false, false, null, 0L));
    private final Object pumpLock = new Object();
    private final boolean manualPump;

    private Thread streamingThread;
    private PlaybackListener listener;
    private PlaybackSlot current = null;
    private PlaybackSlot incoming = null;
    private PlayRequest pending;
    private boolean paused;
    private boolean openAlUnavailableLogged;
    private float configuredMaster = 1.0f;
    private float master = 1.0f;
    private float music = 1.0f;
    private float duckGain = 1.0f;
    private long lastSliderReadMillis = Long.MIN_VALUE;
    private long pauseStartedMillis;
    private long pausedAccumulatedMillis;
    private long delayStartedEffective;
    private long fadeStartedEffective;
    private long fadeDurationMillis;
    private long duckStartedEffective;
    private float duckFrom = 1.0f;
    private float duckTo = 1.0f;
    private boolean fadingOut;
    private boolean crossfading;
    private boolean waitingDelay;
    private long entryDelayMillis;
    private FadeReason fadeOutReason = FadeReason.TRACK_END;
    private String currentTrackId;

    /**
     * Production playback using Minecraft OpenAL, volume sliders, and a streaming thread.
     *
     * @return started playback port
     */
    public static OpenAlStreamingPlayback createDefault() {
        OpenAlStreamingPlayback playback = new OpenAlStreamingPlayback(
                new LwjglOpenAlBinding(),
                FormatSelectingDecoder.factory(),
                new MinecraftVolumeSource(),
                new SystemPlaybackClock(),
                StreamingSettings.defaults(),
                false);
        playback.startThread();
        return playback;
    }

    /**
     * Creates playback with injectable collaborators. When {@code manualPump} is true,
     * callers drive {@link #pump()} instead of a background thread.
     *
     * @param al              OpenAL binding
     * @param decoderFactory  decoder factory
     * @param volumeSource    slider source
     * @param clock           fade clock
     * @param settings        streaming settings
     * @param manualPump      true for tests
     */
    public OpenAlStreamingPlayback(
            OpenAlBinding al,
            VorbisDecoderFactory decoderFactory,
            VolumeSource volumeSource,
            PlaybackClock clock,
            StreamingSettings settings,
            boolean manualPump) {
        this.al = Objects.requireNonNull(al, "al");
        this.decoderFactory = Objects.requireNonNull(decoderFactory, "decoderFactory");
        this.volumeSource = volumeSource == null ? new FixedVolumeSource(1.0f, 1.0f) : volumeSource;
        this.clock = clock == null ? new SystemPlaybackClock() : clock;
        this.settings = settings == null ? StreamingSettings.defaults() : settings;
        this.configuredMaster = this.settings.volumeMaster();
        this.manualPump = manualPump;
        this.slotA = new PlaybackSlot(this.al, this.settings.buffersPerSlot(), this.settings.bufferMillis());
        this.slotB = new PlaybackSlot(this.al, this.settings.buffersPerSlot(), this.settings.bufferMillis());
        refreshSliders(true);
    }

    /**
     * Starts the dedicated daemon streaming thread.
     */
    public void startThread() {
        if (manualPump || !running.compareAndSet(false, true)) {
            return;
        }
        streamingThread = new Thread(this::streamLoop, "aimbient-openal-stream");
        streamingThread.setDaemon(true);
        streamingThread.start();
    }

    @Override
    public void play(LibraryTrack track, PlaybackOptions options) {
        long gen = generation.incrementAndGet();
        if (track != null) {
            Path file = track.file();
            WavLoudnessTrim.schedulePrepare(file).whenComplete((gain, error) -> {
                if (gain != null) {
                    enqueue(() -> applyPreparedTrim(file, gain.floatValue()));
                }
            });
        }
        enqueue(() -> acceptPlay(gen, track, options));
    }

    @Override
    public void setLooping(boolean loop) {
        enqueue(() -> {
            if (current != null) {
                current.setLooping(loop);
            }
            if (incoming != null) {
                incoming.setLooping(loop);
            }
            if (pending != null) {
                pending = pending.withLoop(loop);
            }
        });
    }

    @Override
    public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
        FadeReason fadeReason = reason == null ? FadeReason.TRACK_END : reason;
        enqueue(() -> beginFadeOut(resolveFadeOutMillis(fadeMillis), fadeReason));
    }

    /**
     * Fade-out length from YAML, used when a caller omits a positive duration.
     *
     * @return configured fade-out milliseconds
     */
    public long fadeOutDurationMillis() {
        return settings.fadeOutDurationMillis();
    }

    @Override
    public void setPaused(boolean paused) {
        enqueue(() -> applyPaused(paused));
    }

    @Override
    public void setDucked(boolean ducked) {
        enqueue(() -> applyDucked(ducked));
    }

    @Override
    public void stopAll(FadeReason reason) {
        generation.incrementAndGet();
        enqueue(() -> stopAllNow(reason == null ? FadeReason.SESSION_END : reason, PlaybackEndReason.STOPPED));
    }

    @Override
    public PlaybackSnapshot snapshot() {
        return snapshot.get();
    }

    @Override
    public void setListener(PlaybackListener listener) {
        enqueue(() -> this.listener = listener);
    }

    /**
     * Processes queued commands, fades, and streaming refill. Tests call this directly.
     */
    public void pump() {
        synchronized (pumpLock) {
            drainCommands();
            if (paused) {
                updateSnapshot();
                return;
            }
            refreshSliders(false);
            updateDuck();
            try {
                startPendingIfReady();
                advanceFades();
                pumpSlots();
                startBufferedSlots();
            } catch (RuntimeException ex) {
                LOGGER.warn("OpenAL streaming pump failed: {}", ex.toString());
            }
            updateSnapshot();
        }
    }

    /**
     * Slot fade gain for tests. Index 0 is slot A, 1 is slot B.
     *
     * @param index slot index
     * @return fade gain
     */
    public float slotFadeGain(int index) {
        PlaybackSlot slot = index == 0 ? slotA : slotB;
        return slot.occupied() ? slot.fadeGain() : 0.0f;
    }

    /**
     * Combined source gain last applied to a slot, for tests.
     *
     * @param index slot index
     * @return fade gain of that slot
     */
    public boolean slotOccupied(int index) {
        PlaybackSlot slot = index == 0 ? slotA : slotB;
        return slot.occupied();
    }

    /**
     * Effective gain multiplier: configured master × Minecraft Master × Music × duck.
     * Excludes per-slot fade and per-track loudness trim.
     *
     * @return shared gain
     */
    public float sharedGain() {
        return configuredMaster * master * music * duckGain;
    }

    /**
     * Loudness trim last applied to a slot, for tests. Index 0 is slot A, 1 is slot B.
     *
     * @param index slot index
     * @return trim gain, or 1 when that slot is empty
     */
    public float slotTrimGain(int index) {
        PlaybackSlot slot = index == 0 ? slotA : slotB;
        return slot.occupied() ? slot.trimGain() : 1.0f;
    }

    @Override
    public void close() {
        running.set(false);
        if (streamingThread != null) {
            streamingThread.interrupt();
        }
        stopAll(FadeReason.SESSION_END);
        pump();
    }

    private void streamLoop() {
        while (running.get()) {
            pump();
            try {
                Thread.sleep(10L);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void enqueue(Runnable command) {
        commands.add(command);
        if (manualPump) {
            return;
        }
        if (!running.get()) {
            pump();
        }
    }

    private void drainCommands() {
        Runnable command;
        while ((command = commands.poll()) != null) {
            command.run();
        }
    }

    private void acceptPlay(long gen, LibraryTrack track, PlaybackOptions options) {
        if (gen != generation.get()) {
            return;
        }
        if (track == null || options == null || track.file() == null) {
            failTrack(track == null ? "unknown" : track.id(), "missing track or options");
            return;
        }
        pending = new PlayRequest(gen, track, options);
        waitingDelay = false;
    }

    private void startPendingIfReady() {
        if (pending == null) {
            return;
        }
        if (pending.generation != generation.get()) {
            pending = null;
            return;
        }
        if (!al.isAvailable()) {
            if (!openAlUnavailableLogged) {
                LOGGER.warn("OpenAL is unavailable; playback requests will fail");
                openAlUnavailableLogged = true;
            }
            String id = pending.track.id();
            pending = null;
            failTrack(id, "OpenAL unavailable");
            return;
        }
        PlayRequest request = pending;
        pending = null;
        try {
            beginRequest(request);
        } catch (IOException | RuntimeException ex) {
            failTrack(request.track.id(), ex.getMessage());
        }
    }

    private void beginRequest(PlayRequest request) throws IOException {
        TransitionMode mode = request.options.transition() == null
                ? TransitionMode.START
                : request.options.transition();
        boolean loop = request.options.loop();
        if (mode == TransitionMode.LOOP_CONTINUE && current != null && current.occupied()) {
            current.setLooping(loop);
            return;
        }
        boolean crossfade = mode == TransitionMode.CROSSFADE && current != null && current.occupied();
        if (!crossfade) {
            stopAllNow(FadeReason.HARD_STOP, PlaybackEndReason.STOPPED);
            currentTrackId = request.track.id();
            current = slotA;
            incoming = null;
            openSlot(current, request, loop);
            entryDelayMillis = Math.max(0L, request.options.entryDelayMillis());
            waitingDelay = entryDelayMillis > 0L;
            delayStartedEffective = effectiveNow();
            fadeDurationMillis = Math.max(0L, request.options.fadeInMillis());
            fadeStartedEffective = 0L;
            crossfading = false;
            fadingOut = false;
            if (!waitingDelay) {
                beginStartFade();
            }
            return;
        }
        incoming = current == slotA ? slotB : slotA;
        incoming.release();
        openSlot(incoming, request, loop);
        currentTrackId = request.track.id();
        entryDelayMillis = Math.max(0L, request.options.entryDelayMillis());
        waitingDelay = entryDelayMillis > 0L;
        delayStartedEffective = effectiveNow();
        fadeDurationMillis = Math.max(0L, request.options.fadeInMillis());
        crossfading = true;
        fadingOut = false;
        if (!waitingDelay) {
            beginCrossfade();
        }
    }

    private void applyPreparedTrim(Path file, float gain) {
        if (file == null) {
            return;
        }
        if (current != null && current.matchesFile(file)) {
            current.setTrimGain(gain);
        }
        if (incoming != null && incoming.matchesFile(file)) {
            incoming.setTrimGain(gain);
        }
    }

    private void openSlot(PlaybackSlot slot, PlayRequest request, boolean loop) throws IOException {
        VorbisDecoder decoder = decoderFactory.create();
        try {
            decoder.open(request.track.file());
            // Start path reads stored or cached gain only. Full-file measure stays off this path.
            float trim = WavLoudnessTrim.gainForPlayback(request.track.file());
            slot.prepare(request.track.id(), decoder, loop, trim, request.track.file());
            slot.prebuffer();
            LOGGER.info(
                    "Playback start track={} gain={}",
                    LogSanitizer.sanitize(request.track.id()),
                    trim);
        } catch (IOException | RuntimeException ex) {
            decoder.close();
            slot.release();
            throw ex instanceof IOException ? (IOException) ex : new IOException(ex);
        }
    }

    private void beginStartFade() {
        waitingDelay = false;
        fadeStartedEffective = effectiveNow();
        if (current != null) {
            current.setFadeGain(fadeDurationMillis <= 0L ? 1.0f : 0.0f);
            startWhenBuffered(current);
        }
    }

    private void beginCrossfade() {
        waitingDelay = false;
        fadeStartedEffective = effectiveNow();
        if (incoming != null) {
            incoming.setFadeGain(fadeDurationMillis <= 0L ? 1.0f : 0.0f);
            startWhenBuffered(incoming);
        }
        if (fadeDurationMillis <= 0L && current != null) {
            current.release();
            current = incoming;
            incoming = null;
            crossfading = false;
        }
    }

    private void advanceFades() {
        if (waitingDelay) {
            if (effectiveNow() - delayStartedEffective >= entryDelayMillis) {
                if (crossfading) {
                    beginCrossfade();
                } else {
                    beginStartFade();
                }
            } else {
                return;
            }
        }
        long elapsed = fadeStartedEffective == 0L ? 0L : effectiveNow() - fadeStartedEffective;
        if (crossfading && incoming != null) {
            float t = progress(elapsed, fadeDurationMillis);
            incoming.setFadeGain(settings.curve().fadeIn(t));
            if (current != null) {
                current.setFadeGain(settings.curve().fadeOut(t));
            }
            if (t >= 1.0f) {
                if (current != null) {
                    String oldId = current.trackId();
                    current.release();
                    notifyEnded(oldId, PlaybackEndReason.STOPPED);
                }
                current = incoming;
                incoming = null;
                crossfading = false;
            }
        } else if (fadingOut) {
            float t = progress(elapsed, fadeDurationMillis);
            float gain = settings.curve().fadeOut(t);
            if (current != null) {
                current.setFadeGain(gain);
            }
            if (incoming != null) {
                incoming.setFadeGain(gain);
            }
            if (t >= 1.0f) {
                stopAllNow(fadeOutReason, PlaybackEndReason.STOPPED);
            }
        } else if (current != null && current.started() && fadeDurationMillis > 0L
                && current.fadeGain() < 1.0f) {
            float t = progress(elapsed, fadeDurationMillis);
            current.setFadeGain(settings.curve().fadeIn(t));
        } else if (current != null && current.started() && current.fadeGain() < 1.0f) {
            current.setFadeGain(1.0f);
        }
        applySlotGains();
    }

    private void pumpSlots() {
        pumpSlot(current);
        pumpSlot(incoming);
    }

    private void startBufferedSlots() {
        if (waitingDelay) {
            return;
        }
        if (crossfading) {
            startWhenBuffered(incoming);
            return;
        }
        if (!fadingOut) {
            startWhenBuffered(current);
        }
    }

    private void startWhenBuffered(PlaybackSlot slot) {
        if (slot == null || !slot.occupied() || slot.started()) {
            return;
        }
        slot.startSource();
        if (slot.started()) {
            notifyStarted(slot.trackId());
        }
    }

    private void pumpSlot(PlaybackSlot slot) {
        if (slot == null || !slot.occupied()) {
            return;
        }
        try {
            boolean finished = slot.pump();
            if (finished && slot == current && !crossfading && !fadingOut) {
                String id = slot.trackId();
                slot.release();
                current = null;
                currentTrackId = null;
                notifyEnded(id, PlaybackEndReason.FINISHED);
            }
        } catch (IOException ex) {
            String id = slot.trackId();
            boolean canFinishBuffered = slot.hasQueuedAudio();
            if (canFinishBuffered) {
                LOGGER.warn("Track {} became unreadable; finishing buffered audio", LogSanitizer.sanitize(id));
            } else {
                LOGGER.warn("Track {} failed during playback: {}", LogSanitizer.sanitize(id),
                        LogSanitizer.sanitize(ex.getMessage()));
                slot.release();
                if (slot == current) {
                    current = null;
                    currentTrackId = null;
                }
                if (slot == incoming) {
                    incoming = null;
                }
                notifyEnded(id, PlaybackEndReason.FAILED);
            }
        }
    }

    private long resolveFadeOutMillis(long fadeMillis) {
        if (fadeMillis > 0L) {
            return fadeMillis;
        }
        if (fadeMillis == 0L) {
            return 0L;
        }
        return settings.fadeOutDurationMillis();
    }

    private void beginFadeOut(long fadeMillis, FadeReason reason) {
        pending = null;
        waitingDelay = false;
        crossfading = false;
        fadeOutReason = reason;
        if (fadeMillis <= 0L || (current == null && incoming == null)) {
            stopAllNow(reason, PlaybackEndReason.STOPPED);
            return;
        }
        fadingOut = true;
        fadeDurationMillis = fadeMillis;
        fadeStartedEffective = effectiveNow();
    }

    private void applyPaused(boolean paused) {
        if (this.paused == paused) {
            return;
        }
        this.paused = paused;
        if (paused) {
            pauseStartedMillis = clock.millis();
            pauseSlot(current);
            pauseSlot(incoming);
        } else {
            pausedAccumulatedMillis += Math.max(0L, clock.millis() - pauseStartedMillis);
            resumeSlot(current);
            resumeSlot(incoming);
        }
        updateSnapshot();
    }

    private void applyDucked(boolean ducked) {
        duckFrom = duckGain;
        duckTo = ducked ? settings.duckLevel() : 1.0f;
        duckStartedEffective = effectiveNow();
        if (settings.duckDurationMillis() <= 0L) {
            duckGain = duckTo;
        }
    }

    private void updateDuck() {
        if (Math.abs(duckGain - duckTo) < 0.0001f) {
            duckGain = duckTo;
            return;
        }
        long duration = settings.duckDurationMillis();
        if (duration <= 0L) {
            duckGain = duckTo;
            return;
        }
        float t = progress(effectiveNow() - duckStartedEffective, duration);
        duckGain = duckFrom + (duckTo - duckFrom) * t;
        if (t >= 1.0f) {
            duckGain = duckTo;
        }
        applySlotGains();
    }

    private void stopAllNow(FadeReason reason, PlaybackEndReason endReason) {
        pending = null;
        waitingDelay = false;
        fadingOut = false;
        crossfading = false;
        String currentId = current == null ? null : current.trackId();
        String incomingId = incoming == null ? null : incoming.trackId();
        slotA.release();
        slotB.release();
        current = null;
        incoming = null;
        currentTrackId = null;
        if (currentId != null) {
            notifyEnded(currentId, endReason);
        }
        if (incomingId != null && !incomingId.equals(currentId)) {
            notifyEnded(incomingId, endReason);
        }
        updateSnapshot();
    }

    private void failTrack(String trackId, String message) {
        LOGGER.warn("Playback failed for {}: {}", LogSanitizer.sanitize(trackId),
                LogSanitizer.sanitize(message));
        notifyEnded(trackId, PlaybackEndReason.FAILED);
        updateSnapshot();
    }

    private void notifyStarted(String trackId) {
        PlaybackListener currentListener = listener;
        if (currentListener != null && trackId != null) {
            currentListener.onPlaybackStarted(trackId);
        }
    }

    private void notifyEnded(String trackId, PlaybackEndReason reason) {
        PlaybackListener currentListener = listener;
        if (currentListener != null && trackId != null) {
            currentListener.onPlaybackEnded(trackId, reason);
        }
    }

    private void refreshSliders(boolean force) {
        long now = clock.millis();
        if (!force && lastSliderReadMillis != Long.MIN_VALUE
                && now - lastSliderReadMillis < settings.sliderRefreshMillis()) {
            return;
        }
        master = clamp01(volumeSource.master());
        music = clamp01(volumeSource.music());
        lastSliderReadMillis = now;
        applySlotGains();
    }

    private void applySlotGains() {
        float shared = sharedGain();
        if (current != null) {
            current.applyGain(
                    shared * current.fadeGain() * WavLoudnessTrim.openAlGain(current.trimGain()));
        }
        if (incoming != null) {
            incoming.applyGain(
                    shared * incoming.fadeGain() * WavLoudnessTrim.openAlGain(incoming.trimGain()));
        }
    }

    private void updateSnapshot() {
        PlaybackSlot focus = incoming != null && incoming.occupied() ? incoming : current;
        boolean playing = focus != null && focus.occupied();
        String id = playing ? focus.trackId() : currentTrackId;
        long position = playing ? focus.positionMillis() : 0L;
        int completedLoops = playing ? focus.completedLoops() : 0;
        snapshot.set(new PlaybackSnapshot(playing, paused, id, position, completedLoops));
    }

    private long effectiveNow() {
        long now = clock.millis();
        if (paused) {
            now = pauseStartedMillis;
        }
        return now - pausedAccumulatedMillis;
    }

    private static void pauseSlot(PlaybackSlot slot) {
        if (slot != null) {
            slot.pause();
        }
    }

    private static void resumeSlot(PlaybackSlot slot) {
        if (slot != null) {
            slot.resume();
        }
    }

    private static float progress(long elapsed, long duration) {
        if (duration <= 0L) {
            return 1.0f;
        }
        if (elapsed <= 0L) {
            return 0.0f;
        }
        if (elapsed >= duration) {
            return 1.0f;
        }
        return (float) elapsed / (float) duration;
    }

    private static float clamp01(float value) {
        if (value < 0.0f) {
            return 0.0f;
        }
        if (value > 1.0f) {
            return 1.0f;
        }
        return value;
    }

    private static final class PlayRequest {
        private final long generation;
        private final LibraryTrack track;
        private final PlaybackOptions options;

        private PlayRequest(long generation, LibraryTrack track, PlaybackOptions options) {
            this.generation = generation;
            this.track = track;
            this.options = options;
        }

        private PlayRequest withLoop(boolean loop) {
            PlaybackOptions updated = new PlaybackOptions(
                    options.transition(),
                    options.fadeInMillis(),
                    options.entryDelayMillis(),
                    loop);
            return new PlayRequest(generation, track, updated);
        }
    }
}
