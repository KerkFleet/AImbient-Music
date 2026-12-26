package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Combat and boss loop wraps crossfade; ambient stays non-looping.
 */
class PlaybackSlotLoopCrossfadeTest {

    private static final int SAMPLE_RATE = 8_000;
    private static final short HEAD = 12_000;
    private static final short TAIL = -8_000;
    private static final short BODY = 4_000;

    @Test
    @DisplayName("Combat and boss wrap crossfades tail into head over 1.5-2.0 s")
    void combatBossWrapCrossfadesTailIntoHead() throws Exception {
        int frames = SAMPLE_RATE * 8;
        short[] pcm = toneTrack(frames, 0, 0);
        short[] uploaded = playLooping(pcm, true, 10_000L);

        int crossfade = LoopCrossfade.crossfadeFrames(SAMPLE_RATE, frames);
        double seconds = crossfade / (double) SAMPLE_RATE;
        assertTrue(seconds >= 1.5d && seconds <= 2.0d, "crossfade window must stay in 1.5-2.0 s");

        int wrapStart = frames - crossfade;
        assertTrue(uploaded.length > wrapStart + crossfade, "loop wrap must emit mixed audio");
        assertEquals(TAIL, uploaded[wrapStart - 1], "audio before the wrap stays on the tail");
        assertEquals(HEAD, uploaded[wrapStart + crossfade], "audio after the wrap stays on the head");

        int maxStep = 0;
        int silent = 0;
        int longestSilent = 0;
        for (int i = wrapStart; i < wrapStart + crossfade; i++) {
            int step = Math.abs(uploaded[i] - uploaded[i - 1]);
            maxStep = Math.max(maxStep, step);
            if (Math.abs(uploaded[i]) < LoopCrossfade.SILENCE_ABS_THRESHOLD) {
                silent++;
                longestSilent = Math.max(longestSilent, silent);
            } else {
                silent = 0;
            }
        }
        int hardJump = Math.abs(HEAD - TAIL);
        assertTrue(maxStep < hardJump / 4, "wrap must not contain a discontinuous step or click");
        assertTrue(longestSilent < SAMPLE_RATE / 20, "wrap must not contain a silent gap");
        assertTrue(uploaded[wrapStart] < TAIL + 500, "crossfade starts on the tail");
        assertTrue(uploaded[wrapStart + crossfade - 1] > HEAD - 500, "crossfade ends on the head");
    }

    @Test
    @DisplayName("Loop wrap trims leading and trailing near-silence so the seam has no silent gap")
    void loopWrapTrimsEdgeSilence() throws Exception {
        int silence = SAMPLE_RATE / 2;
        int tone = SAMPLE_RATE * 8;
        short[] pcm = toneTrack(tone, silence, silence);
        short[] uploaded = playLooping(pcm, true, 10_000L);

        int playable = tone;
        int crossfade = LoopCrossfade.crossfadeFrames(SAMPLE_RATE, playable);
        int wrapStart = playable - crossfade;
        assertTrue(uploaded.length > wrapStart + crossfade);
        int longestSilent = 0;
        int silent = 0;
        for (int i = wrapStart - 8; i < wrapStart + crossfade + 8; i++) {
            if (Math.abs(uploaded[i]) < LoopCrossfade.SILENCE_ABS_THRESHOLD) {
                silent++;
                longestSilent = Math.max(longestSilent, silent);
            } else {
                silent = 0;
            }
        }
        assertTrue(longestSilent < SAMPLE_RATE / 20, "trimmed wrap must not play a silent gap");
        assertTrue(Math.abs(uploaded[0]) >= LoopCrossfade.SILENCE_ABS_THRESHOLD,
                "leading near-silence is skipped on looping playback");
    }

    @Test
    @DisplayName("Silence trim never removes more than 2.0 s from one end")
    void silenceTrimCapsAtTwoSeconds() throws Exception {
        int silence = SAMPLE_RATE * 3;
        int tone = SAMPLE_RATE * 8;
        short[] pcm = toneTrack(tone, silence, 0);
        short[] uploaded = playLooping(pcm, true, 2_000L);

        int cap = LoopCrossfade.trimCapFrames(SAMPLE_RATE, pcm.length);
        assertEquals(SAMPLE_RATE * 2, cap);
        int remainingLead = silence - cap;
        assertTrue(uploaded.length > remainingLead);
        int silent = 0;
        while (silent < uploaded.length
                && Math.abs(uploaded[silent]) < LoopCrossfade.SILENCE_ABS_THRESHOLD) {
            silent++;
        }
        assertTrue(Math.abs(silent - remainingLead) <= 2, "only 2.0 s of leading silence is trimmed");
        assertTrue(Math.abs(uploaded[remainingLead]) >= LoopCrossfade.SILENCE_ABS_THRESHOLD);
    }

    @Test
    @DisplayName("Short looping files clamp safely and keep playing")
    void shortFilesClampSafely() throws Exception {
        int frames = SAMPLE_RATE * 2;
        short[] pcm = toneTrack(frames, 0, 0);
        FakeClock clock = new FakeClock(1_000L);
        FakeOpenAlBinding al = new FakeOpenAlBinding(clock);
        PlaybackSlot slot = new PlaybackSlot(al, 4, 250);
        slot.prepare("short-combat", new SyntheticPcmDecoder(pcm, 1, SAMPLE_RATE), true, 1.0f);
        slot.startSource();

        int crossfade = LoopCrossfade.crossfadeFrames(SAMPLE_RATE, frames);
        assertTrue(crossfade < LoopCrossfade.framesForSeconds(SAMPLE_RATE, LoopCrossfade.CROSSFADE_SECONDS));
        assertTrue(frames < 3 * LoopCrossfade.framesForSeconds(SAMPLE_RATE, LoopCrossfade.CROSSFADE_SECONDS));

        boolean finished = false;
        for (int i = 0; i < 40; i++) {
            clock.advance(250L);
            finished = slot.pump();
            assertFalse(finished, "short looping file must keep wrapping");
        }
        assertTrue(al.uploadedPcm().length > frames, "short file must emit more than one pass");
        slot.release();
        assertEquals(0, al.createdSourceCount());
    }

    @Test
    @DisplayName("A 100 ms stereo looping file fills 250 ms buffers and keeps wrapping")
    void shortStereoLoopFillsStandardBuffers() throws Exception {
        int rate = 44_100;
        int frames = 4_410;
        short[] pcm = new short[frames * 2];
        for (int i = 0; i < frames; i++) {
            short sample = (short) (i < frames / 2 ? 9_000 : -7_000);
            pcm[i * 2] = sample;
            pcm[i * 2 + 1] = sample;
        }
        FakeClock clock = new FakeClock(1_000L);
        FakeOpenAlBinding al = new FakeOpenAlBinding(clock);
        PlaybackSlot slot = new PlaybackSlot(al, 4, 250);
        slot.prepare("short-stereo", new SyntheticPcmDecoder(pcm, 2, rate), true, 1.0f);
        slot.startSource();
        for (int i = 0; i < 8; i++) {
            clock.advance(250L);
            assertFalse(slot.pump(), "short stereo loop must stay open");
        }
        assertTrue(al.uploadedPcm().length > pcm.length);
        slot.release();
    }

    @Test
    @DisplayName("Loop wraps increment completedLoops and prepare or release resets it")
    void completedLoopsIncrementOnWrapAndResetOnPrepareAndRelease() throws Exception {
        int frames = SAMPLE_RATE * 8;
        short[] pcm = toneTrack(frames, 0, 0);
        FakeClock clock = new FakeClock(1_000L);
        FakeOpenAlBinding al = new FakeOpenAlBinding(clock);
        PlaybackSlot slot = new PlaybackSlot(al, 4, 250);
        slot.prepare("combat-wrap", new SyntheticPcmDecoder(pcm, 1, SAMPLE_RATE), true, 1.0f);
        slot.startSource();
        assertEquals(0, slot.completedLoops());

        pumpUntilCompletedLoops(slot, clock, 1);
        assertEquals(1, slot.completedLoops());
        pumpUntilCompletedLoops(slot, clock, 2);
        assertEquals(2, slot.completedLoops());

        slot.prepare("combat-wrap-again", new SyntheticPcmDecoder(pcm, 1, SAMPLE_RATE), true, 1.0f);
        assertEquals(0, slot.completedLoops(), "prepare resets completedLoops");
        slot.startSource();
        pumpUntilCompletedLoops(slot, clock, 1);
        assertEquals(1, slot.completedLoops());

        slot.release();
        assertEquals(0, slot.completedLoops(), "release resets completedLoops");
    }

    @Test
    @DisplayName("Ambient tracks do not loop")
    void ambientTracksDoNotLoop() throws Exception {
        int frames = SAMPLE_RATE * 2;
        short[] pcm = toneTrack(frames, SAMPLE_RATE / 4, SAMPLE_RATE / 4);
        FakeClock clock = new FakeClock(1_000L);
        FakeOpenAlBinding al = new FakeOpenAlBinding(clock);
        PlaybackSlot slot = new PlaybackSlot(al, 4, 250);
        slot.prepare("ambient", new SyntheticPcmDecoder(pcm, 1, SAMPLE_RATE), false, 1.0f);
        slot.startSource();

        boolean finished = false;
        for (int i = 0; i < 30 && !finished; i++) {
            clock.advance(250L);
            finished = slot.pump();
        }
        assertTrue(finished, "ambient playback ends after one pass");
        short[] uploaded = al.uploadedPcm();
        assertEquals(pcm.length, uploaded.length, "ambient must play the file once without wrapping");
        assertEquals(0, uploaded[0], "ambient keeps leading silence instead of looping trim");
        slot.release();
    }

    private static void pumpUntilCompletedLoops(PlaybackSlot slot, FakeClock clock, int target)
            throws IOException {
        for (int i = 0; i < 160 && slot.completedLoops() < target; i++) {
            clock.advance(250L);
            assertFalse(slot.pump(), "looping playback must stay open while wrapping");
        }
        assertTrue(slot.completedLoops() >= target, "loop wrap must increment completedLoops");
    }

    private static short[] playLooping(short[] pcm, boolean loop, long playMillis) throws IOException {
        FakeClock clock = new FakeClock(1_000L);
        FakeOpenAlBinding al = new FakeOpenAlBinding(clock);
        PlaybackSlot slot = new PlaybackSlot(al, 4, 250);
        slot.prepare("loop", new SyntheticPcmDecoder(pcm, 1, SAMPLE_RATE), loop, 1.0f);
        slot.startSource();
        long played = 0L;
        while (played < playMillis) {
            clock.advance(250L);
            slot.pump();
            played += 250L;
        }
        short[] uploaded = al.uploadedPcm();
        slot.release();
        return uploaded;
    }

    private static short[] toneTrack(int toneFrames, int leadingSilence, int trailingSilence) {
        short[] pcm = new short[leadingSilence + toneFrames + trailingSilence];
        int headFrames = Math.min(toneFrames / 4, SAMPLE_RATE * 2);
        int tailFrames = Math.min(toneFrames / 4, SAMPLE_RATE * 2);
        for (int i = 0; i < toneFrames; i++) {
            short sample = BODY;
            if (i < headFrames) {
                sample = HEAD;
            } else if (i >= toneFrames - tailFrames) {
                sample = TAIL;
            }
            pcm[leadingSilence + i] = sample;
        }
        return pcm;
    }

    private static final class SyntheticPcmDecoder implements VorbisDecoder {

        private final short[] pcm;
        private final int channels;
        private final int sampleRate;
        private int frame;

        private SyntheticPcmDecoder(short[] pcm, int channels, int sampleRate) {
            this.pcm = pcm;
            this.channels = channels;
            this.sampleRate = sampleRate;
        }

        @Override
        public VorbisDecoder open(Path file) {
            frame = 0;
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
            return pcm.length / channels;
        }

        @Override
        public long durationMillis() {
            return (totalFrames() * 1000L) / sampleRate;
        }

        @Override
        public short[] decodeFrames(int maxFrames) {
            int remaining = totalFrames() - frame;
            int frames = Math.min(Math.max(0, maxFrames), remaining);
            if (frames <= 0) {
                return new short[0];
            }
            short[] out = new short[frames * channels];
            System.arraycopy(pcm, frame * channels, out, 0, out.length);
            frame += frames;
            return out;
        }

        @Override
        public void seekStart() {
            frame = 0;
        }

        @Override
        public int framesDecoded() {
            return frame;
        }

        @Override
        public void close() {
            frame = 0;
        }
    }
}
