package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.FlaggedTrackIndex;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.generation.GenerationBudgetGate;
import com.kerkfleet.aimbientmusic.generation.LastSelectLibrary;

/**
 * Fake-clock director coverage for flag-skip fade, next selection, generation
 * roll comparison, and all-flagged quiet behavior.
 */
class MusicDirectorFlagSkipTest {

    private static final long SEED = 17L;
    private static final long GATE_SEED = 26L;

    @Test
    @DisplayName("Flag skip fades 1.5 s and the next track is different and non-flagged")
    void nextTrackIsDifferentAndNonFlagged() {
        Harness harness = playingTwoTracks();
        String first = harness.audio.currentTrackId;
        harness.flags.flag(first, "");
        harness.library.setFlaggedTracks(harness.flags);
        assertTrue(harness.director.skipPlayingTrack());
        assertEquals(1_500L, harness.audio.fades.get(harness.audio.fades.size() - 1).fadeMillis());
        assertEquals(FadeReason.SOFT_INTERRUPT,
                harness.audio.fades.get(harness.audio.fades.size() - 1).reason());

        harness.hold(1_500L);
        harness.completeEntryDelay();
        String next = harness.audio.currentTrackId;
        assertTrue(next != null && !next.equals(first));
        assertFalse(harness.flags.excludes(next, ""));
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
    }

    @Test
    @DisplayName("Next selection matches an identical run with that track excluded")
    void nextSelectionMatchesExcludedLibraryIncludingGenerationCalls() {
        Comparison flagged = Comparison.playThenSkip(true);
        Comparison excluded = Comparison.playThenSkip(false);
        assertEquals(excluded.nextTrackId, flagged.nextTrackId);
        assertEquals(excluded.generationRequests, flagged.generationRequests);
        assertEquals(excluded.selectCountAfterSkip, flagged.selectCountAfterSkip);
        assertEquals(excluded.state, flagged.state);
        assertEquals(excluded.generationSent, flagged.generationSent);
    }

    @Test
    @DisplayName("All matching tracks flagged stays quiet and does not generate at 0 percent")
    void allFlaggedQuietWhenGenerationRollCannotSend() {
        Harness harness = playingOneTrack(0);
        String only = harness.audio.currentTrackId;
        harness.flags.flag(only, "");
        harness.library.setFlaggedTracks(harness.flags);
        int generations = harness.generation.requests.size();
        harness.director.skipPlayingTrack();
        harness.hold(1_500L);
        harness.completeEntryDelay();
        harness.hold(2_000L);

        assertTrue(harness.audio.currentTrackId == null);
        assertEquals(generations, harness.generation.requests.size());
        assertTrue(harness.director.consumeAllFlaggedToast());
        assertFalse(harness.director.consumeAllFlaggedToast());
        assertFalse(harness.director.flagSkipGuardActive());
    }

    @Test
    @DisplayName("All flagged still uses the normal generation roll when frequency is 100")
    void allFlaggedUsesNormalGenerationRoll() {
        Harness harness = playingOneTrack(100);
        harness.generation.availability = GenerationAvailability.AVAILABLE;
        String only = harness.audio.currentTrackId;
        harness.flags.flag(only, "");
        harness.library.setFlaggedTracks(harness.flags);
        int generations = harness.innerRequests();
        harness.director.skipPlayingTrack();
        harness.hold(1_500L);

        assertEquals(generations + 1, harness.innerRequests());
        assertTrue(harness.gate.lastRequestSent());
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertTrue(harness.audio.currentTrackId == null
                || !harness.flags.excludes(harness.audio.currentTrackId, ""));
    }

    @Test
    @DisplayName("All-flagged toast fires once per context change")
    void allFlaggedToastOncePerContextChange() {
        Harness harness = playingOneTrack(0);
        harness.flags.flag(harness.audio.currentTrackId, "");
        harness.library.setFlaggedTracks(harness.flags);
        harness.director.skipPlayingTrack();
        harness.hold(1_500L);
        assertTrue(harness.director.consumeAllFlaggedToast());
        harness.hold(3_000L);
        assertFalse(harness.director.consumeAllFlaggedToast());

        harness.holdUntilForest();
        harness.hold(2_000L);
        assertTrue(harness.director.consumeAllFlaggedToast());
        harness.hold(3_000L);
        assertFalse(harness.director.consumeAllFlaggedToast());
    }

    private static Harness playingTwoTracks() {
        Harness harness = new Harness(SEED, 0, true);
        harness.finishWarmup();
        harness.completeEntryDelay();
        harness.hold(8_000L);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }

    private static Harness playingOneTrack(int generationFrequency) {
        Harness harness = new Harness(SEED, generationFrequency, false);
        harness.generation.availability = GenerationAvailability.UNAVAILABLE;
        harness.finishWarmup();
        harness.completeEntryDelay();
        harness.hold(8_000L);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }

    private static final class Comparison {
        final String nextTrackId;
        final int generationRequests;
        final int selectCountAfterSkip;
        final MusicDirectorState state;
        final boolean generationSent;

        private Comparison(
                String nextTrackId,
                int generationRequests,
                int selectCountAfterSkip,
                MusicDirectorState state,
                boolean generationSent) {
            this.nextTrackId = nextTrackId;
            this.generationRequests = generationRequests;
            this.selectCountAfterSkip = selectCountAfterSkip;
            this.state = state;
            this.generationSent = generationSent;
        }

        static Comparison playThenSkip(boolean recordFlag) {
            Harness harness = new Harness(SEED, 100, true);
            harness.generation.availability = GenerationAvailability.UNAVAILABLE;
            harness.finishWarmup();
            harness.completeEntryDelay();
            harness.hold(8_000L);
            harness.completeEntryDelay();
            String first = harness.audio.currentTrackId;
            if (first == null) {
                throw new AssertionError("a track must be playing before flag skip");
            }
            int selectsBefore = harness.library.selectCount;
            harness.generation.availability = GenerationAvailability.AVAILABLE;
            if (recordFlag) {
                harness.flags.flag(first, "");
                harness.library.setFlaggedTracks(harness.flags);
            } else {
                harness.library.excludeWithoutRecordingFlag(first);
            }
            harness.director.skipPlayingTrack();
            harness.hold(1_500L);
            harness.completeEntryDelay();
            return new Comparison(
                    harness.audio.currentTrackId,
                    harness.innerRequests(),
                    harness.library.selectCount - selectsBefore,
                    harness.director.state(),
                    harness.gate.lastRequestSent());
        }
    }

    private static final class Harness {
        final MutableClock clock = new MutableClock(0L);
        final FlagAwareLibrary library;
        final FakeAudioPlayback audio = new FakeAudioPlayback();
        final FakeGenerationPort generation = new FakeGenerationPort();
        final FlaggedTrackIndex flags = new FlaggedTrackIndex();
        final LastSelectLibrary lastSelect;
        final GenerationBudgetGate gate;
        final MusicDirector director;
        ContextSnapshot current = Snapshots.plains();

        Harness(long seed, int generationFrequency, boolean twoTracks) {
            this.library = new FlagAwareLibrary(twoTracks);
            this.lastSelect = new LastSelectLibrary(library);
            this.gate = new GenerationBudgetGate(
                    generation,
                    SeededRandom.of(GATE_SEED),
                    () -> generationFrequency,
                    lastSelect);
            this.director = new MusicDirector(
                    clock,
                    SeededRandom.of(seed),
                    lastSelect,
                    audio,
                    gate,
                    DirectorSettings.defaults().withGenerationFrequency(generationFrequency));
            library.setFlaggedTracks(flags);
            lastSelect.setFlaggedTracks(flags);
        }

        int innerRequests() {
            return generation.requests.size();
        }

        void observe(ContextSnapshot snapshot) {
            current = snapshot;
            director.onTick(snapshot);
        }

        void hold(long durationMillis) {
            long remaining = durationMillis;
            while (remaining > 0L) {
                long step = Math.min(1_000L, remaining);
                clock.advance(step);
                observe(current);
                remaining -= step;
            }
        }

        void finishWarmup() {
            observe(Snapshots.plains());
            hold(DirectorSettings.DEFAULT_WARMUP_MILLIS);
        }

        void completeEntryDelay() {
            if (director.waitingForEntryDelay()) {
                hold(director.entryDelayDurationMillis());
            }
        }

        void holdUntilForest() {
            ContextSnapshot forest = Snapshots.builder().biomeId("minecraft:forest").build();
            long held = 0L;
            while ((director.settled() == null
                    || !"minecraft:forest".equals(director.settled().biomeId()))
                    && held < 30_000L) {
                hold(forest, 1_000L);
                held += 1_000L;
            }
        }

        void hold(ContextSnapshot snapshot, long durationMillis) {
            current = snapshot;
            long remaining = durationMillis;
            while (remaining > 0L) {
                long step = Math.min(1_000L, remaining);
                clock.advance(step);
                observe(snapshot);
                remaining -= step;
            }
        }
    }

    private static final class FlagAwareLibrary implements TrackLibraryPort {
        private final Map<String, LibraryTrack> tracks = new LinkedHashMap<>();
        private FlaggedTrackIndex flags = new FlaggedTrackIndex();
        int selectCount;
        private boolean lastAllFlagged;

        FlagAwareLibrary(boolean twoTracks) {
            tracks.put("track-a", track("track-a"));
            if (twoTracks) {
                tracks.put("track-b", track("track-b"));
            }
        }

        void excludeWithoutRecordingFlag(String trackId) {
            tracks.remove(trackId);
        }

        @Override
        public Optional<LibraryTrack> select(TrackRequest request) {
            selectCount++;
            lastAllFlagged = false;
            LibraryTrack open = null;
            boolean any = false;
            for (LibraryTrack track : tracks.values()) {
                any = true;
                if (!flags.excludes(track.id(), "")) {
                    open = track;
                    break;
                }
            }
            if (open == null && any) {
                lastAllFlagged = true;
            }
            return Optional.ofNullable(open);
        }

        @Override
        public void recordPlayed(String trackId) {
            // Recency is unused in these flag-skip checks.
        }

        @Override
        public void markUnplayable(String trackId) {
            tracks.remove(trackId);
        }

        @Override
        public void setFlaggedTracks(FlaggedTrackIndex index) {
            this.flags = index == null ? new FlaggedTrackIndex() : index;
        }

        @Override
        public boolean lastSelectAllMatchingFlagged() {
            return lastAllFlagged;
        }

        private static LibraryTrack track(String id) {
            return new LibraryTrack(
                    id, Path.of("fake", id + ".ogg"), 105_000L, TrackLengthBucket.MEDIUM, null, false, true);
        }
    }
}
