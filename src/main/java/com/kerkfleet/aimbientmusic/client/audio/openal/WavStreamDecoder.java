package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

import com.kerkfleet.aimbientmusic.library.WavPcmHeader;

/**
 * Chunked 16-bit PCM WAV decoder. Reads small PCM windows through
 * {@code javax.sound.sampled} instead of loading the whole track.
 */
public final class WavStreamDecoder implements VorbisDecoder {

    private AudioInputStream stream;
    private int channels;
    private int sampleRate;
    private int totalFrames;
    private int framesDecoded;
    private int frameSize;
    private Path file;

    /**
     * Factory for a new WAV decoder.
     *
     * @return factory
     */
    public static VorbisDecoderFactory factory() {
        return WavStreamDecoder::new;
    }

    @Override
    public VorbisDecoder open(Path path) throws IOException {
        close();
        if (path == null || !Files.isRegularFile(path)) {
            throw new IOException("WAV file is missing: " + path);
        }
        if (Files.size(path) <= 0L) {
            throw new IOException("WAV file is empty: " + path);
        }
        WavPcmHeader header = WavPcmHeader.parse(path);
        AudioInputStream opened;
        try {
            opened = AudioSystem.getAudioInputStream(path.toFile());
        } catch (UnsupportedAudioFileException ex) {
            throw new IOException("Not a readable WAV stream: " + path, ex);
        }
        AudioFormat format = opened.getFormat();
        if (format.getEncoding() != AudioFormat.Encoding.PCM_SIGNED
                || format.getSampleSizeInBits() != 16
                || format.getChannels() < 1
                || format.getChannels() > 2
                || format.getSampleRate() <= 0f) {
            closeQuietly(opened);
            throw new IOException("Unsupported WAV encoding: " + path);
        }
        this.stream = opened;
        this.channels = header.channels();
        this.sampleRate = header.sampleRate();
        this.totalFrames = header.totalFrames();
        this.framesDecoded = 0;
        this.frameSize = channels * 2;
        this.file = path;
        if (totalFrames <= 0) {
            close();
            throw new IOException("WAV stream has no samples: " + path);
        }
        return this;
    }

    @Override
    public int channels() {
        return channels;
    }

    @Override
    public int sampleRate() {
        return sampleRate;
    }

    @Override
    public int totalFrames() {
        return totalFrames;
    }

    @Override
    public long durationMillis() {
        if (sampleRate <= 0 || totalFrames <= 0) {
            return 0L;
        }
        return (totalFrames * 1000L) / sampleRate;
    }

    @Override
    public short[] decodeFrames(int maxFrames) throws IOException {
        ensureOpen();
        if (maxFrames <= 0) {
            return new short[0];
        }
        if (!Files.isRegularFile(file)) {
            throw new IOException("WAV file disappeared: " + file);
        }
        int remaining = Math.max(0, totalFrames - framesDecoded);
        int frames = Math.min(maxFrames, remaining);
        if (frames <= 0) {
            return new short[0];
        }
        byte[] bytes = new byte[frames * frameSize];
        int read = readFully(stream, bytes);
        if (read <= 0) {
            if (framesDecoded == 0) {
                throw new IOException("WAV stream produced no samples: " + file);
            }
            return new short[0];
        }
        int decodedFrames = read / frameSize;
        short[] pcm = new short[decodedFrames * channels];
        int sample = 0;
        for (int i = 0; i + 1 < decodedFrames * frameSize; i += 2) {
            int lo = bytes[i] & 0xff;
            int hi = bytes[i + 1];
            pcm[sample++] = (short) ((hi << 8) | lo);
        }
        framesDecoded += decodedFrames;
        return pcm;
    }

    @Override
    public void seekStart() throws IOException {
        Path current = file;
        close();
        open(current);
    }

    @Override
    public int framesDecoded() {
        return framesDecoded;
    }

    @Override
    public void close() {
        closeQuietly(stream);
        stream = null;
        framesDecoded = 0;
    }

    private void ensureOpen() throws IOException {
        if (stream == null) {
            throw new IOException("WAV decoder is closed");
        }
    }

    private static int readFully(AudioInputStream in, byte[] dest) throws IOException {
        int offset = 0;
        while (offset < dest.length) {
            int read = in.read(dest, offset, dest.length - offset);
            if (read < 0) {
                return offset;
            }
            offset += read;
        }
        return offset;
    }

    private static void closeQuietly(AudioInputStream opened) {
        if (opened == null) {
            return;
        }
        try {
            opened.close();
        } catch (IOException ex) {
            // Closing a finished stream is best-effort; the next open replaces it.
            return;
        }
    }
}
