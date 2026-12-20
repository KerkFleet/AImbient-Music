package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Opens {@code .wav} with {@link WavStreamDecoder} and {@code .ogg} with
 * {@link VorbisStreamDecoder} so both formats share the OpenAL streaming slot.
 */
public final class FormatSelectingDecoder implements VorbisDecoder {

    private VorbisDecoder delegate;

    /**
     * Factory that selects a decoder from the file extension at {@code open}.
     *
     * @return factory
     */
    public static VorbisDecoderFactory factory() {
        return FormatSelectingDecoder::new;
    }

    @Override
    public VorbisDecoder open(Path file) throws IOException {
        close();
        delegate = isWav(file) ? new WavStreamDecoder() : new VorbisStreamDecoder();
        try {
            delegate.open(file);
        } catch (IOException | RuntimeException ex) {
            close();
            throw ex instanceof IOException ? (IOException) ex : new IOException(ex);
        }
        return this;
    }

    @Override
    public int channels() {
        return delegate == null ? 0 : delegate.channels();
    }

    @Override
    public int sampleRate() {
        return delegate == null ? 0 : delegate.sampleRate();
    }

    @Override
    public int totalFrames() {
        return delegate == null ? 0 : delegate.totalFrames();
    }

    @Override
    public long durationMillis() {
        return delegate == null ? 0L : delegate.durationMillis();
    }

    @Override
    public short[] decodeFrames(int maxFrames) throws IOException {
        return requireDelegate().decodeFrames(maxFrames);
    }

    @Override
    public void seekStart() throws IOException {
        requireDelegate().seekStart();
    }

    @Override
    public int framesDecoded() {
        return delegate == null ? 0 : delegate.framesDecoded();
    }

    @Override
    public void close() {
        if (delegate != null) {
            delegate.close();
            delegate = null;
        }
    }

    static boolean isWav(Path file) {
        if (file == null) {
            return false;
        }
        Path fileName = file.getFileName();
        if (fileName == null) {
            return false;
        }
        return fileName.toString().toLowerCase(Locale.ROOT).endsWith(".wav");
    }

    private VorbisDecoder requireDelegate() throws IOException {
        VorbisDecoder current = delegate;
        if (current == null) {
            throw new IOException("Stream decoder is closed");
        }
        return current;
    }
}
