package com.kerkfleet.aimbientmusic.client.audio.openal;

/**
 * Loop-seam helpers: near-silence trim, short-file clamps, and equal-power mix.
 */
final class LoopCrossfade {

    static final double CROSSFADE_SECONDS = 1.75d;
    static final double SILENCE_TRIM_CAP_SECONDS = 2.0d;
    static final double SILENCE_DBFS = -50.0d;
    static final int SILENCE_ABS_THRESHOLD = silenceThreshold();

    private LoopCrossfade() {
    }

    static int framesForSeconds(int sampleRate, double seconds) {
        if (sampleRate <= 0 || seconds <= 0.0d) {
            return 0;
        }
        return Math.max(0, (int) Math.round(sampleRate * seconds));
    }

    /**
     * Maximum frames trimmed from one end. Never exceeds 2.0 s, and never
     * consumes the last remaining frame of a short file.
     *
     * @param sampleRate  stream rate
     * @param totalFrames stream length
     * @return trim cap in frames
     */
    static int trimCapFrames(int sampleRate, int totalFrames) {
        int cap = framesForSeconds(sampleRate, SILENCE_TRIM_CAP_SECONDS);
        if (totalFrames <= 1) {
            return 0;
        }
        return Math.max(0, Math.min(cap, totalFrames - 1));
    }

    /**
     * Crossfade length for a playable loop body. Files shorter than 3× the
     * 1.75 s window use one third of the playable length.
     *
     * @param sampleRate     stream rate
     * @param playableFrames frames remaining after silence trim
     * @return crossfade frames, or 0 when a fade cannot fit
     */
    static int crossfadeFrames(int sampleRate, int playableFrames) {
        int desired = framesForSeconds(sampleRate, CROSSFADE_SECONDS);
        if (playableFrames <= 1 || desired <= 0) {
            return 0;
        }
        if (playableFrames < 3 * desired) {
            return Math.max(0, playableFrames / 3);
        }
        return Math.min(desired, playableFrames - 1);
    }

    /**
     * Frames to hold before the loop point so trailing trim and the crossfade
     * can run before those samples are queued.
     *
     * @param sampleRate  stream rate
     * @param totalFrames stream length
     * @return lookahead frames
     */
    static int lookaheadFrames(int sampleRate, int totalFrames) {
        int want = trimCapFrames(sampleRate, totalFrames) + framesForSeconds(sampleRate, CROSSFADE_SECONDS);
        if (totalFrames > 0) {
            return Math.min(totalFrames, Math.max(0, want));
        }
        return Math.max(0, want);
    }

    static int leadingSilentFrames(short[] pcm, int channels, int maxFrames) {
        if (pcm == null || channels <= 0 || maxFrames <= 0) {
            return 0;
        }
        int frames = pcm.length / channels;
        int limit = Math.min(frames, maxFrames);
        int silent = 0;
        while (silent < limit && frameSilent(pcm, silent * channels, channels)) {
            silent++;
        }
        return silent;
    }

    static int trailingSilentFrames(short[] pcm, int sampleCount, int channels, int maxFrames) {
        if (pcm == null || channels <= 0 || sampleCount <= 0 || maxFrames <= 0) {
            return 0;
        }
        int frames = sampleCount / channels;
        int limit = Math.min(frames, maxFrames);
        int silent = 0;
        while (silent < limit && frameSilent(pcm, (frames - 1 - silent) * channels, channels)) {
            silent++;
        }
        return silent;
    }

    static short[] mixEqualPower(short[] tail, short[] head, int channels) {
        if (tail == null || head == null || channels <= 0) {
            return new short[0];
        }
        int frames = Math.min(tail.length, head.length) / channels;
        if (frames <= 0) {
            return new short[0];
        }
        short[] mixed = new short[frames * channels];
        for (int i = 0; i < frames; i++) {
            float t = frames == 1 ? 1.0f : (float) i / (float) (frames - 1);
            float fadeOut = (float) Math.cos(t * Math.PI * 0.5d);
            float fadeIn = (float) Math.sin(t * Math.PI * 0.5d);
            for (int c = 0; c < channels; c++) {
                int idx = i * channels + c;
                int sample = Math.round(tail[idx] * fadeOut + head[idx] * fadeIn);
                mixed[idx] = clampSample(sample);
            }
        }
        return mixed;
    }

    private static boolean frameSilent(short[] pcm, int offset, int channels) {
        if (offset < 0 || offset + channels > pcm.length) {
            return true;
        }
        for (int c = 0; c < channels; c++) {
            int sample = pcm[offset + c];
            if (sample > SILENCE_ABS_THRESHOLD || sample < -SILENCE_ABS_THRESHOLD) {
                return false;
            }
        }
        return true;
    }

    private static int silenceThreshold() {
        double linear = Math.pow(10.0d, SILENCE_DBFS / 20.0d);
        return Math.max(1, (int) Math.round(linear * 32768.0d));
    }

    private static short clampSample(int sample) {
        if (sample > Short.MAX_VALUE) {
            return Short.MAX_VALUE;
        }
        if (sample < Short.MIN_VALUE) {
            return Short.MIN_VALUE;
        }
        return (short) sample;
    }
}
