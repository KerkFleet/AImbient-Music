package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.io.IOException;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import org.lwjgl.stb.STBVorbis;
import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * Chunked STBVorbis decoder. Opens a file handle and decodes small PCM windows
 * instead of loading the whole track.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class VorbisStreamDecoder implements VorbisDecoder {

    private long handle;
    private int channels;
    private int sampleRate;
    private int totalFrames;
    private int framesDecoded;
    private Path file;

    /**
     * Factory for a new STB decoder.
     *
     * @return factory
     */
    public static VorbisDecoderFactory factory() {
        return VorbisStreamDecoder::new;
    }

    @Override
    public VorbisDecoder open(Path path) throws IOException {
        close();
        if (path == null || !Files.isRegularFile(path)) {
            throw new IOException("Vorbis file is missing: " + path);
        }
        if (Files.size(path) <= 0L) {
            throw new IOException("Vorbis file is empty: " + path);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer error = stack.mallocInt(1);
            long opened = STBVorbis.stb_vorbis_open_filename(path.toAbsolutePath().toString(), error, null);
            if (opened == MemoryUtil.NULL) {
                throw new IOException("Not a readable Vorbis stream: " + path + " (error " + error.get(0) + ")");
            }
            this.handle = opened;
        }
        try (STBVorbisInfo info = STBVorbisInfo.malloc()) {
            STBVorbis.stb_vorbis_get_info(handle, info);
            this.channels = info.channels();
            this.sampleRate = info.sample_rate();
        }
        if (channels < 1 || channels > 2 || sampleRate <= 0) {
            close();
            throw new IOException("Unsupported Vorbis layout: channels=" + channels + " rate=" + sampleRate);
        }
        this.totalFrames = STBVorbis.stb_vorbis_stream_length_in_samples(handle);
        this.framesDecoded = 0;
        this.file = path;
        if (totalFrames <= 0) {
            close();
            throw new IOException("Vorbis stream has no samples: " + path);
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
            throw new IOException("Vorbis file disappeared: " + file);
        }
        int remaining = Math.max(0, totalFrames - framesDecoded);
        int frames = Math.min(maxFrames, remaining);
        if (frames <= 0) {
            return new short[0];
        }
        short[] pcm = new short[frames * channels];
        int decoded = STBVorbis.stb_vorbis_get_samples_short_interleaved(handle, channels, pcm);
        if (decoded < 0) {
            throw new IOException("Vorbis decode failed: " + file);
        }
        if (decoded == 0) {
            if (framesDecoded == 0) {
                throw new IOException("Vorbis stream produced no samples: " + file);
            }
            return new short[0];
        }
        framesDecoded += decoded;
        if (decoded == frames) {
            return pcm;
        }
        short[] trimmed = new short[decoded * channels];
        System.arraycopy(pcm, 0, trimmed, 0, trimmed.length);
        return trimmed;
    }

    @Override
    public void seekStart() throws IOException {
        ensureOpen();
        if (!STBVorbis.stb_vorbis_seek_start(handle)) {
            throw new IOException("Vorbis seek failed: " + file);
        }
        framesDecoded = 0;
    }

    @Override
    public int framesDecoded() {
        return framesDecoded;
    }

    @Override
    public void close() {
        if (handle != MemoryUtil.NULL) {
            STBVorbis.stb_vorbis_close(handle);
            handle = MemoryUtil.NULL;
        }
        framesDecoded = 0;
    }

    private void ensureOpen() throws IOException {
        if (handle == MemoryUtil.NULL) {
            throw new IOException("Vorbis decoder is closed");
        }
    }
}
