package com.kerkfleet.aimbientmusic.foundation.infrastructure;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;

/**
 * Plays local audio files. A missing mixer or a missing file is logged and
 * leaves the engine stopped. Those failures do not escape to the caller.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class MinecraftAudioEngine implements AudioEngine {

    private static final Logger LOGGER = LogManager.getLogger(MinecraftAudioEngine.class);

    private final Object lock = new Object();
    private volatile Clip clip;
    private volatile IAudioTrack currentTrack;
    private volatile PlaybackState playbackState = PlaybackState.STOPPED;
    private volatile float volume = 1.0f;
    private volatile ExecutorService fadeExecutor;
    private final AtomicInteger playbackEpoch = new AtomicInteger();

    @Override
    public CompletableFuture<Void> play(IAudioTrack track, float volume, boolean loop) {
        int epoch = playbackEpoch.get();
        try {
            openAndStart(track, clamp(volume), loop, epoch);
            return CompletableFuture.completedFuture(null);
        } catch (LineUnavailableException | IllegalArgumentException ex) {
            return failed("Audio mixer is unavailable", ex);
        } catch (NoSuchFileException | FileNotFoundException ex) {
            return failed("Audio file is missing", ex);
        } catch (Exception ex) {
            return failed("Audio playback failed", ex);
        }
    }

    @Override
    public CompletableFuture<Void> stop() {
        try {
            synchronized (lock) {
                closeClip();
                currentTrack = null;
                playbackState = PlaybackState.STOPPED;
            }
            return CompletableFuture.completedFuture(null);
        } catch (Exception ex) {
            return failed("Audio stop failed", ex);
        }
    }

    @Override
    public void suppressPlayback() {
        playbackEpoch.incrementAndGet();
        stop();
    }

    @Override
    public CompletableFuture<Void> pause() {
        try {
            synchronized (lock) {
                Clip current = clip;
                if (current != null) {
                    current.stop();
                }
                if (playbackState == PlaybackState.PLAYING || playbackState == PlaybackState.FADING_IN) {
                    playbackState = PlaybackState.PAUSED;
                }
            }
            return CompletableFuture.completedFuture(null);
        } catch (Exception ex) {
            return failed("Audio pause failed", ex);
        }
    }

    @Override
    public CompletableFuture<Void> resume() {
        try {
            synchronized (lock) {
                Clip current = clip;
                if (current != null && playbackState == PlaybackState.PAUSED) {
                    current.start();
                    playbackState = PlaybackState.PLAYING;
                }
            }
            return CompletableFuture.completedFuture(null);
        } catch (Exception ex) {
            return failed("Audio resume failed", ex);
        }
    }

    @Override
    public CompletableFuture<Void> setVolume(float volume) {
        try {
            float clamped = clamp(volume);
            synchronized (lock) {
                this.volume = clamped;
                applyVolume(clip, clamped);
            }
            return CompletableFuture.completedFuture(null);
        } catch (Exception ex) {
            return failed("Audio volume change failed", ex);
        }
    }

    @Override
    public CompletableFuture<Void> fadeIn(IAudioTrack track, long durationMillis, float targetVolume) {
        float target = clamp(targetVolume);
        if (durationMillis <= 0L) {
            return play(track, target, track != null && track.shouldLoop());
        }
        int epoch = playbackEpoch.get();
        try {
            openAndStart(track, 0.0f, track != null && track.shouldLoop(), epoch);
        } catch (LineUnavailableException | IllegalArgumentException ex) {
            return failed("Audio mixer is unavailable", ex);
        } catch (NoSuchFileException | FileNotFoundException ex) {
            return failed("Audio file is missing", ex);
        } catch (Exception ex) {
            return failed("Audio playback failed", ex);
        }
        synchronized (lock) {
            playbackState = PlaybackState.FADING_IN;
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            fades().execute(() -> runFade(future, target, durationMillis, true));
        } catch (RuntimeException ex) {
            LOGGER.error("Could not start audio fade: {}", ex.getMessage(), ex);
            synchronized (lock) {
                applyVolume(clip, target);
                playbackState = PlaybackState.PLAYING;
            }
            future.complete(null);
        }
        return future;
    }

    @Override
    public CompletableFuture<Void> fadeOut(long durationMillis) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            synchronized (lock) {
                if (clip == null) {
                    playbackState = PlaybackState.STOPPED;
                    future.complete(null);
                    return future;
                }
                playbackState = PlaybackState.FADING_OUT;
            }
            fades().execute(() -> {
                runFade(future, 0.0f, Math.max(0L, durationMillis), false);
                stop();
            });
        } catch (Exception ex) {
            LOGGER.error("Audio fade out failed: {}", ex.getMessage(), ex);
            stop();
            future.complete(null);
        }
        return future;
    }

    @Override
    public CompletableFuture<Void> crossfade(IAudioTrack newTrack, long durationMillis, float targetVolume) {
        try {
            stop().join();
            return fadeIn(newTrack, durationMillis, targetVolume);
        } catch (Exception ex) {
            return failed("Audio crossfade failed", ex);
        }
    }

    @Override
    public Optional<IAudioTrack> getCurrentTrack() {
        return Optional.ofNullable(currentTrack);
    }

    @Override
    public PlaybackState getPlaybackState() {
        return playbackState;
    }

    @Override
    public long getCurrentPosition() {
        try {
            Clip current = clip;
            if (current == null) {
                return -1L;
            }
            return current.getMicrosecondPosition() / 1000L;
        } catch (RuntimeException ex) {
            LOGGER.error("Could not read audio position: {}", ex.getMessage(), ex);
            return -1L;
        }
    }

    @Override
    public float getCurrentVolume() {
        return volume;
    }

    @Override
    public boolean isPlaying() {
        try {
            Clip current = clip;
            if (current == null || !current.isRunning()) {
                return false;
            }
            PlaybackState state = playbackState;
            return state == PlaybackState.PLAYING
                    || state == PlaybackState.FADING_IN
                    || state == PlaybackState.CROSSFADING;
        } catch (RuntimeException ex) {
            LOGGER.error("Could not read audio playback state: {}", ex.getMessage(), ex);
            return false;
        }
    }

    @Override
    public boolean isPaused() {
        return playbackState == PlaybackState.PAUSED;
    }

    @Override
    public boolean isFading() {
        PlaybackState state = playbackState;
        return state != null && state.isFading();
    }

    @Override
    public String[] getSupportedFormats() {
        return new String[] {"wav"};
    }

    @Override
    public CompletableFuture<Void> preload(IAudioTrack track) {
        try {
            requireFile(track);
            LOGGER.debug("Local track is present for preload: {}", track.getId());
            return CompletableFuture.completedFuture(null);
        } catch (NoSuchFileException ex) {
            return failed("Audio file is missing", ex);
        } catch (Exception ex) {
            return failed("Audio preload failed", ex);
        }
    }

    @Override
    public void unload(IAudioTrack track) {
        try {
            synchronized (lock) {
                if (track != null && currentTrack != null && track.getId().equals(currentTrack.getId())) {
                    closeClip();
                    currentTrack = null;
                    playbackState = PlaybackState.STOPPED;
                }
            }
        } catch (Exception ex) {
            LOGGER.error("Audio unload failed: {}", ex.getMessage(), ex);
            playbackState = PlaybackState.ERROR;
        }
    }

    @Override
    public void shutdown() {
        try {
            synchronized (lock) {
                closeClip();
                currentTrack = null;
                playbackState = PlaybackState.STOPPED;
            }
        } catch (Exception ex) {
            LOGGER.error("Audio shutdown failed: {}", ex.getMessage(), ex);
            playbackState = PlaybackState.ERROR;
        }
        ExecutorService executor = fadeExecutor;
        fadeExecutor = null;
        if (executor != null) {
            executor.shutdownNow();
        }
        LOGGER.debug("Audio engine shut down");
    }

    private void openAndStart(IAudioTrack track, float startVolume, boolean loopTrack, int epoch)
            throws Exception {
        if (playbackEpoch.get() != epoch) {
            throw new IllegalStateException("Playback stopped because the player left");
        }
        Path path = requireFile(track);
        AudioInputStream stream = null;
        Clip opened = null;
        try {
            stream = AudioSystem.getAudioInputStream(path.toFile());
            opened = AudioSystem.getClip();
            opened.open(stream);
        } catch (Exception ex) {
            if (opened != null) {
                opened.close();
            }
            throw ex;
        } finally {
            if (stream != null) {
                try {
                    stream.close();
                } catch (IOException ex) {
                    LOGGER.debug("Could not close audio stream: {}", ex.getMessage());
                }
            }
        }
        synchronized (lock) {
            if (playbackEpoch.get() != epoch) {
                opened.close();
                throw new IllegalStateException("Playback stopped because the player left");
            }
            closeClip();
            clip = opened;
            try {
                applyVolume(opened, startVolume);
                if (loopTrack) {
                    opened.loop(Clip.LOOP_CONTINUOUSLY);
                } else {
                    opened.start();
                }
                currentTrack = track;
                volume = startVolume;
                playbackState = PlaybackState.PLAYING;
            } catch (RuntimeException ex) {
                closeClip();
                throw ex;
            }
        }
        LOGGER.debug("Started local audio {} loop={}", track.getId(), Boolean.valueOf(loopTrack));
    }

    private Path requireFile(IAudioTrack track) throws NoSuchFileException {
        if (track == null) {
            throw new NoSuchFileException("missing track");
        }
        String audioPath = track.getAudioPath();
        if (audioPath == null || audioPath.isBlank()) {
            throw new NoSuchFileException(track.getId() == null ? "missing" : track.getId());
        }
        Path path;
        try {
            path = Path.of(audioPath);
        } catch (RuntimeException ex) {
            throw new NoSuchFileException(audioPath);
        }
        if (!Files.isRegularFile(path)) {
            throw new NoSuchFileException(path.toString());
        }
        return path;
    }

    private void runFade(CompletableFuture<Void> future, float target, long durationMillis, boolean stayOpen) {
        try {
            int steps = (int) Math.max(1L, durationMillis / 50L);
            float start;
            synchronized (lock) {
                start = volume;
            }
            for (int step = 1; step <= steps; step++) {
                if (Thread.currentThread().isInterrupted()) {
                    break;
                }
                float portion = step / (float) steps;
                float next = start + (target - start) * portion;
                synchronized (lock) {
                    applyVolume(clip, next);
                    volume = clamp(next);
                }
                long pause = durationMillis / steps;
                if (pause > 0L) {
                    Thread.sleep(pause);
                }
            }
            synchronized (lock) {
                if (stayOpen && playbackState == PlaybackState.FADING_IN) {
                    playbackState = PlaybackState.PLAYING;
                }
            }
            future.complete(null);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            LOGGER.error("Audio fade interrupted: {}", ex.getMessage(), ex);
            future.complete(null);
        } catch (Exception ex) {
            LOGGER.error("Audio fade failed: {}", ex.getMessage(), ex);
            playbackState = PlaybackState.ERROR;
            future.complete(null);
        }
    }

    private void applyVolume(Clip targetClip, float level) {
        if (targetClip == null) {
            return;
        }
        try {
            if (!targetClip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                return;
            }
            FloatControl gain = (FloatControl) targetClip.getControl(FloatControl.Type.MASTER_GAIN);
            float unit = clamp(level);
            float decibels = unit <= 0.0001f
                    ? gain.getMinimum()
                    : (float) (20.0 * Math.log10(unit));
            if (decibels < gain.getMinimum()) {
                decibels = gain.getMinimum();
            }
            if (decibels > gain.getMaximum()) {
                decibels = gain.getMaximum();
            }
            gain.setValue(decibels);
        } catch (RuntimeException ex) {
            LOGGER.error("Could not set audio volume: {}", ex.getMessage(), ex);
        }
    }

    private void closeClip() {
        Clip current = clip;
        clip = null;
        if (current == null) {
            return;
        }
        try {
            current.stop();
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not stop clip: {}", ex.getMessage());
        }
        try {
            current.close();
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not close clip: {}", ex.getMessage());
        }
    }

    private CompletableFuture<Void> failed(String message, Exception ex) {
        LOGGER.error("{}: {}", message, ex.getMessage(), ex);
        try {
            synchronized (lock) {
                closeClip();
                currentTrack = null;
                playbackState = PlaybackState.ERROR;
            }
        } catch (RuntimeException closeEx) {
            LOGGER.error("Could not reset audio after failure: {}", closeEx.getMessage(), closeEx);
            playbackState = PlaybackState.ERROR;
        }
        return CompletableFuture.completedFuture(null);
    }

    private ExecutorService fades() {
        ExecutorService existing = fadeExecutor;
        if (existing != null) {
            return existing;
        }
        synchronized (lock) {
            if (fadeExecutor == null) {
                fadeExecutor = Executors.newSingleThreadExecutor(runnable -> {
                    Thread thread = new Thread(runnable, "aimbient-local-audio");
                    thread.setDaemon(true);
                    return thread;
                });
            }
            return fadeExecutor;
        }
    }

    private static float clamp(float level) {
        if (Float.isNaN(level) || level < 0.0f) {
            return 0.0f;
        }
        if (level > 1.0f) {
            return 1.0f;
        }
        return level;
    }
}
