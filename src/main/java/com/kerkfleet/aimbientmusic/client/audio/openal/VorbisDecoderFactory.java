package com.kerkfleet.aimbientmusic.client.audio.openal;

/**
 * Creates a fresh decoder for each play request.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
@FunctionalInterface
public interface VorbisDecoderFactory {

    /**
     * Returns a closed decoder ready to {@link VorbisDecoder#open(java.nio.file.Path)}.
     *
     * @return new decoder instance
     */
    VorbisDecoder create();
}
