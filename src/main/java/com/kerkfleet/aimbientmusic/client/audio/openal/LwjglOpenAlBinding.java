package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.nio.ShortBuffer;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;

/**
 * OpenAL binding that uses Minecraft's existing LWJGL context.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class LwjglOpenAlBinding implements OpenAlBinding {

    @Override
    public boolean isAvailable() {
        try {
            return ALC10.alcGetCurrentContext() != 0L;
        } catch (RuntimeException | UnsatisfiedLinkError ex) {
            return false;
        }
    }

    @Override
    public int genSource() {
        int source = AL10.alGenSources();
        // Music is non-positional: keep the source at the listener and disable distance attenuation.
        AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
        AL10.alSource3f(source, AL10.AL_POSITION, 0.0f, 0.0f, 0.0f);
        AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0.0f);
        return source;
    }

    @Override
    public int genBuffer() {
        return AL10.alGenBuffers();
    }

    @Override
    public void bufferData(int buffer, int format, ShortBuffer pcm, int sampleRate) {
        AL10.alBufferData(buffer, format, pcm, sampleRate);
    }

    @Override
    public void sourceQueueBuffers(int source, int buffer) {
        AL10.alSourceQueueBuffers(source, buffer);
    }

    @Override
    public int sourceUnqueueBuffers(int source) {
        return AL10.alSourceUnqueueBuffers(source);
    }

    @Override
    public void sourcePlay(int source) {
        AL10.alSourcePlay(source);
    }

    @Override
    public void sourcePause(int source) {
        AL10.alSourcePause(source);
    }

    @Override
    public void sourceStop(int source) {
        AL10.alSourceStop(source);
    }

    @Override
    public boolean isSource(int source) {
        if (source == 0 || !isAvailable()) {
            return false;
        }
        try {
            return AL10.alIsSource(source);
        } catch (RuntimeException | UnsatisfiedLinkError ex) {
            return false;
        }
    }

    @Override
    public void sourceGain(int source, float gain) {
        AL10.alSourcef(source, AL10.AL_GAIN, gain);
    }

    @Override
    public int getSourcei(int source, int param) {
        return AL10.alGetSourcei(source, param);
    }

    @Override
    public void deleteSource(int source) {
        AL10.alDeleteSources(source);
    }

    @Override
    public void deleteBuffer(int buffer) {
        AL10.alDeleteBuffers(buffer);
    }
}
