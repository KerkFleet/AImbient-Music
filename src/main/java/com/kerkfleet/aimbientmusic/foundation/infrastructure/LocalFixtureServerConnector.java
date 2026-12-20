package com.kerkfleet.aimbientmusic.foundation.infrastructure;

import java.io.ByteArrayOutputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * In-memory music fixture. {@link #generateTrack} writes a short PCM WAV
 * and completes immediately. This connector does not open a socket and does
 * not read a server address.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class LocalFixtureServerConnector implements ServerConnector {

    private static final Logger LOGGER = LogManager.getLogger(LocalFixtureServerConnector.class);

    /** Longest tone this fixture will build, in seconds. */
    static final int MAX_SECONDS = 1;

    private static final int SAMPLE_RATE = 8000;
    private static final int TONE_HZ = 440;
    private static final int AMPLITUDE = 6000;
    private static final String FIXTURE_VERSION = "local-fixture";

    private final AtomicBoolean closed = new AtomicBoolean(false);

    /**
     * Creates a connector whose fixture is available until {@link #close()}.
     */
    public LocalFixtureServerConnector() {
        LOGGER.debug("Local audio fixture ready");
    }

    @Override
    public CompletableFuture<byte[]> generateTrack(IGameContext context, int durationSeconds) {
        if (closed.get()) {
            LOGGER.error("Local fixture is closed; no audio was built");
            return CompletableFuture.failedFuture(new IllegalStateException("Local audio fixture is closed"));
        }
        int seconds = clampSeconds(durationSeconds);
        byte[] wav = buildWav(seconds);
        LOGGER.debug("Built local fixture wav: {} bytes, contextPresent={}",
                wav.length, Boolean.valueOf(context != null));
        return CompletableFuture.completedFuture(wav);
    }

    @Override
    public CompletableFuture<Boolean> isServerAvailable() {
        return CompletableFuture.completedFuture(Boolean.valueOf(!closed.get()));
    }

    @Override
    public CompletableFuture<ServerStatus> getServerStatus() {
        boolean available = !closed.get();
        return CompletableFuture.completedFuture(
                new ServerStatus(available, 0, 1L, FIXTURE_VERSION));
    }

    @Override
    public CompletableFuture<Long> estimateGenerationTime(int durationSeconds) {
        return CompletableFuture.completedFuture(Long.valueOf(1L));
    }

    @Override
    public CompletableFuture<Boolean> cancelGeneration(String requestId) {
        LOGGER.debug("Local fixture has no remote request to cancel: {}", requestId);
        return CompletableFuture.completedFuture(Boolean.valueOf(!closed.get()));
    }

    @Override
    public int getMaxTrackDuration() {
        return MAX_SECONDS;
    }

    @Override
    public long getConnectionTimeout() {
        return 0L;
    }

    @Override
    public void close() {
        closed.set(true);
        LOGGER.debug("Local audio fixture closed");
    }

    private static int clampSeconds(int durationSeconds) {
        if (durationSeconds < 1) {
            return 1;
        }
        if (durationSeconds > MAX_SECONDS) {
            return MAX_SECONDS;
        }
        return durationSeconds;
    }

    /**
     * Builds a 16-bit mono PCM WAV in memory.
     *
     * @param seconds tone length, already clamped to the fixture maximum
     * @return wav bytes, including the header
     */
    private static byte[] buildWav(int seconds) {
        int samples = SAMPLE_RATE * seconds;
        int dataBytes = samples * 2;
        ByteArrayOutputStream out = new ByteArrayOutputStream(44 + dataBytes);
        writeAscii(out, "RIFF");
        writeIntLE(out, 36 + dataBytes);
        writeAscii(out, "WAVE");
        writeAscii(out, "fmt ");
        writeIntLE(out, 16);
        writeShortLE(out, 1);
        writeShortLE(out, 1);
        writeIntLE(out, SAMPLE_RATE);
        writeIntLE(out, SAMPLE_RATE * 2);
        writeShortLE(out, 2);
        writeShortLE(out, 16);
        writeAscii(out, "data");
        writeIntLE(out, dataBytes);
        for (int i = 0; i < samples; i++) {
            double angle = 2.0 * Math.PI * TONE_HZ * i / SAMPLE_RATE;
            int sample = (int) Math.round(Math.sin(angle) * AMPLITUDE);
            writeShortLE(out, sample);
        }
        return out.toByteArray();
    }

    private static void writeAscii(ByteArrayOutputStream out, String text) {
        for (int i = 0; i < text.length(); i++) {
            out.write(text.charAt(i));
        }
    }

    private static void writeShortLE(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    private static void writeIntLE(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
        out.write((value >> 16) & 0xff);
        out.write((value >> 24) & 0xff);
    }
}
