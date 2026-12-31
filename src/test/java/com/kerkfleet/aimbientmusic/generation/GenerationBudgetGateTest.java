package com.kerkfleet.aimbientmusic.generation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.DirectorSettings;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirector;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Spec DW-13 and DW-17: generation budget gate with a fixed seed and fake ports.
 */
class GenerationBudgetGateTest {

    private static final long GATE_SEED = 26L;
    private static final long DIRECTOR_SEED = 34L;
    private static final int MATCHING_STARTS = 12;

    @Test
    @DisplayName("Background requests follow the effective-frequency roll")
    void backgroundRequestsFollowEffectiveFrequencyRoll() {
        Harness harness = Harness.available(25);
        boolean[] shouldSend = expectedBackgroundSends(25, 20);
        int sent = 0;
        for (int i = 0; i < 20; i++) {
            harness.match(true, 1);
            harness.gate.noteTrackStarted();
            harness.gate.complete(harness.lastRequestId());
            harness.gate.requestAsync(sampleRequest(), "bg-" + i);
            if (shouldSend[i]) {
                sent++;
                assertEquals(sent, harness.inner.requests.size());
                assertEquals("bg-" + i, harness.inner.requestIds.get(sent - 1));
            } else {
                assertEquals(sent, harness.inner.requests.size());
            }
        }
        assertTrue(sent > 0);
        assertTrue(sent < 20);
    }

    @Test
    @DisplayName("Background requests never overlap an in-flight generation")
    void backgroundRequestsNeverOverlap() {
        Harness harness = Harness.available(100);
        harness.match(true, 1);
        harness.gate.requestAsync(sampleRequest(), "first");
        harness.gate.noteTrackStarted();
        harness.gate.requestAsync(sampleRequest(), "second");

        assertEquals(List.of("first"), harness.inner.requestIds);
        assertTrue(harness.gate.inFlight());
    }

    @Test
    @DisplayName("At least one track start separates two background generations")
    void trackStartSeparatesBackgroundGenerations() {
        Harness harness = Harness.available(100);
        harness.match(true, 1);
        harness.gate.requestAsync(sampleRequest(), "first");
        harness.gate.complete("first");
        harness.gate.requestAsync(sampleRequest(), "too-soon");
        assertEquals(List.of("first"), harness.inner.requestIds);

        harness.gate.noteTrackStarted();
        harness.gate.requestAsync(sampleRequest(), "after-start");
        assertEquals(List.of("first", "after-start"), harness.inner.requestIds);
    }

    @Test
    @DisplayName("No-match LOADING_OR_GENERATING always requests when nothing is in flight")
    void noMatchAlwaysRequestsWhenIdle() {
        Harness harness = Harness.available(25);
        harness.match(false);
        harness.gate.requestAsync(sampleRequest(), "load-1");
        assertEquals(List.of("load-1"), harness.inner.requestIds);

        harness.gate.complete("load-1");
        harness.gate.requestAsync(sampleRequest(), "load-2");
        assertEquals(List.of("load-1", "load-2"), harness.inner.requestIds);
    }

    @Test
    @DisplayName("No-match waits instead of spending a second credit while generation is in flight")
    void noMatchWaitsWhenGenerationInFlight() {
        Harness harness = Harness.available(100);
        harness.match(true, 1);
        harness.gate.requestAsync(sampleRequest(), "background");
        harness.match(false);
        harness.gate.requestAsync(sampleRequest(), "no-match");

        assertEquals(List.of("background"), harness.inner.requestIds);

        harness.gate.complete("background");
        harness.gate.requestAsync(sampleRequest(), "no-match-after");
        assertEquals(List.of("background", "no-match-after"), harness.inner.requestIds);
    }

    @Test
    @DisplayName("Effective frequency 0% never sends background or no-match requests")
    void zeroEffectiveFrequencyNeverSends() {
        Harness harness = Harness.available(0);
        harness.match(true, 1);
        harness.gate.requestAsync(sampleRequest(), "bg");
        harness.match(false);
        harness.gate.requestAsync(sampleRequest(), "load");

        assertTrue(harness.inner.requests.isEmpty());
        assertFalse(harness.gate.inFlight());
    }

    @Test
    @DisplayName("Rung 1-2 background requests follow the normal effective-frequency roll")
    void rungOneAndTwoFollowNormalEffectiveFrequencyRoll() {
        assertBackgroundRollsMatch(1, 25, 25);
        assertBackgroundRollsMatch(2, 25, 25);
    }

    @Test
    @DisplayName("Rung 3-4 background requests roll against min(100, 2 x effective)")
    void rungThreeAndFourRollAgainstDoubledEffectiveFrequency() {
        assertBackgroundRollsMatch(3, 25, 50);
        assertBackgroundRollsMatch(4, 25, 50);
        assertBackgroundRollsMatch(3, 60, 100);
        assertBackgroundRollsMatch(4, 80, 100);
    }

    @Test
    @DisplayName("Effective frequency 0% never generates at any rung or on no-match")
    void zeroEffectiveFrequencyNeverSendsAtAnyRung() {
        Harness harness = Harness.available(0);
        for (int rung = 1; rung <= 4; rung++) {
            harness.match(true, rung);
            harness.gate.noteTrackStarted();
            harness.gate.requestAsync(sampleRequest(), "rung-" + rung);
        }
        harness.match(false);
        harness.gate.requestAsync(sampleRequest(), "load");

        assertTrue(harness.inner.requests.isEmpty());
        assertFalse(harness.gate.inFlight());
    }

    @Test
    @DisplayName("Rung 3-4 still never overlap an in-flight generation")
    void weakMatchRequestsNeverOverlap() {
        Harness harness = Harness.available(100);
        harness.match(true, 4);
        harness.gate.requestAsync(sampleRequest(), "first");
        harness.gate.noteTrackStarted();
        harness.gate.requestAsync(sampleRequest(), "second");

        assertEquals(List.of("first"), harness.inner.requestIds);
        assertTrue(harness.gate.inFlight());
    }

    @Test
    @DisplayName("Rung 3-4 still require one track start between generations")
    void weakMatchTrackStartSeparatesGenerations() {
        Harness harness = Harness.available(100);
        harness.match(true, 3);
        harness.gate.requestAsync(sampleRequest(), "first");
        harness.gate.complete("first");
        harness.gate.requestAsync(sampleRequest(), "too-soon");
        assertEquals(List.of("first"), harness.inner.requestIds);

        harness.gate.noteTrackStarted();
        harness.gate.requestAsync(sampleRequest(), "after-start");
        assertEquals(List.of("first", "after-start"), harness.inner.requestIds);
    }

    @Test
    @DisplayName("Unavailable generation never sends, including on a weak match")
    void unavailableGenerationNeverSendsOnWeakMatch() {
        Harness harness = Harness.available(100);
        harness.inner.availability = GenerationAvailability.UNAVAILABLE;
        harness.match(true, 4);
        harness.gate.requestAsync(sampleRequest(), "weak");
        harness.match(false);
        harness.gate.requestAsync(sampleRequest(), "load");

        assertTrue(harness.inner.requests.isEmpty());
        assertFalse(harness.gate.inFlight());
    }

    @Test
    @DisplayName("A passed eligible roll reports that generation was sent")
    void passedEligibleRollReportsRequestSent() {
        Harness harness = Harness.available(100);
        harness.match(true, 1);
        harness.gate.requestAsync(sampleRequest(), "wait-1");

        assertTrue(harness.gate.lastRequestSent());
        assertTrue(harness.gate.inFlight());
        assertEquals(List.of("wait-1"), harness.inner.requestIds);
    }

    @Test
    @DisplayName("A failed roll, 0% frequency, or unavailable generation does not report a send")
    void failedRollZeroOrUnavailableDoesNotReportSend() {
        Harness failed = Harness.available(0);
        failed.match(true, 1);
        failed.gate.requestAsync(sampleRequest(), "zero");
        assertFalse(failed.gate.lastRequestSent());
        assertFalse(failed.gate.inFlight());

        Harness unavailable = Harness.available(100);
        unavailable.inner.availability = GenerationAvailability.UNAVAILABLE;
        unavailable.match(true, 1);
        unavailable.gate.requestAsync(sampleRequest(), "offline");
        assertFalse(unavailable.gate.lastRequestSent());
        assertTrue(unavailable.inner.requests.isEmpty());

        Harness rolled = Harness.available(25);
        boolean[] shouldSend = expectedBackgroundSends(25, 20);
        for (int i = 0; i < 20; i++) {
            rolled.match(true, 1);
            rolled.gate.noteTrackStarted();
            rolled.gate.complete(rolled.lastRequestId());
            rolled.gate.requestAsync(sampleRequest(), "roll-" + i);
            assertEquals(shouldSend[i], rolled.gate.lastRequestSent());
        }
    }

    @Test
    @DisplayName("Cancel lets a later matching request send without another track start")
    void cancelAllowsALaterSendWithoutAnotherTrackStart() {
        Harness harness = Harness.available(100);
        harness.match(true, 1);
        harness.gate.requestAsync(sampleRequest(), "first");
        harness.gate.cancel("first");
        harness.gate.requestAsync(sampleRequest(), "after-cancel");

        assertEquals(List.of("first", "after-cancel"), harness.inner.requestIds);
        assertTrue(harness.gate.lastRequestSent());
        assertTrue(harness.gate.inFlight());
    }

    @Test
    @DisplayName("Cancel on session end still reaches the inner port")
    void cancelReachesInnerPort() {
        Harness harness = Harness.available(100);
        harness.match(false);
        harness.gate.requestAsync(sampleRequest(), "session-1");
        harness.gate.cancel("session-1");

        assertEquals(List.of("session-1"), harness.inner.cancelled);
        assertFalse(harness.gate.inFlight());
    }

    @Test
    @DisplayName("Last-select library records the match without selecting again")
    void lastSelectLibraryDoesNotSelectAgain() {
        CountingLibrary inner = new CountingLibrary(true);
        LastSelectLibrary library = new LastSelectLibrary(inner);
        AtomicInteger starts = new AtomicInteger();
        library.setTrackStartedListener(starts::incrementAndGet);

        Optional<LibraryTrack> match = library.select(sampleRequest());
        assertTrue(match.isPresent());
        assertTrue(library.lastSelectHadPlayableMatch());
        assertEquals(OptionalInt.of(1), library.lastSelectionRung());
        assertEquals(1, inner.selectCount);

        inner.matchAvailable = false;
        assertTrue(library.select(sampleRequest()).isEmpty());
        assertFalse(library.lastSelectHadPlayableMatch());
        assertTrue(library.lastSelectionRung().isEmpty());
        assertEquals(2, inner.selectCount);

        library.recordPlayed("track-1");
        assertEquals(1, starts.get());
        assertEquals(List.of("track-1"), inner.played);
    }

    @Test
    @DisplayName("AVAILABLE plus saved frequency 25% does not generate on every matching track start")
    void availableFrequency25DoesNotGenerateOnEveryMatchingTrackStart() {
        int ungated = runMatchingStarts(false);
        int gated = runMatchingStarts(true);

        assertEquals(MATCHING_STARTS, ungated);
        assertTrue(gated < MATCHING_STARTS,
                "gated inner requests=" + gated + " matching starts=" + MATCHING_STARTS);
        assertTrue(gated >= 0);
    }

    @Test
    @DisplayName("Fake clock: rung 4 at 25% generates more often than rung 1")
    void weakMatchGeneratesMoreOftenThanStrongMatchOnFakeClock() {
        int strong = runMatchingStarts(true, 1);
        int weak = runMatchingStarts(true, 4);

        assertTrue(strong < MATCHING_STARTS,
                "rung 1 inner requests=" + strong + " matching starts=" + MATCHING_STARTS);
        assertTrue(weak > strong,
                "rung 4 inner requests=" + weak + " rung 1 inner requests=" + strong);
        assertTrue(weak <= MATCHING_STARTS);
    }

    private static int runMatchingStarts(boolean gated) {
        return runMatchingStarts(gated, 1);
    }

    private static int runMatchingStarts(boolean gated, int rung) {
        FakeClock clock = new FakeClock();
        CountingLibrary innerLibrary = new CountingLibrary(true);
        innerLibrary.reportedRung = rung;
        LastSelectLibrary library = new LastSelectLibrary(innerLibrary);
        FakeAudio audio = new FakeAudio();
        FakeGeneration inner = new FakeGeneration();
        inner.availability = GenerationAvailability.AVAILABLE;
        GenerationPort generation = inner;
        GenerationBudgetGate gate = null;
        if (gated) {
            gate = new GenerationBudgetGate(
                    inner,
                    seeded(GATE_SEED),
                    () -> 25,
                    library);
            library.setTrackStartedListener(gate::noteTrackStarted);
            generation = gate;
        }
        DirectorSettings settings = new DirectorSettings(
                MusicFrequency.CONTINUOUS,
                TrackLengthPreference.DYNAMIC,
                25,
                1.0,
                0.17,
                0.45,
                0L,
                6_000L,
                8_000L,
                25_000L,
                3,
                60_000L,
                420_000L,
                150_000L,
                DirectorSettings.AUTO_FADE_IN_MILLIS);
        MusicDirector director = new MusicDirector(
                clock,
                seeded(DIRECTOR_SEED),
                library,
                audio,
                generation,
                settings);
        ContextSnapshot snapshot = plains();
        director.onTick(snapshot);
        int starts = 0;
        int ticks = 0;
        while (starts < MATCHING_STARTS && ticks < 500) {
            ticks++;
            if (director.waitingForEntryDelay()) {
                clock.advance(Math.max(1_000L, director.entryDelayDurationMillis()));
                director.onTick(snapshot);
            }
            if (director.state() == MusicDirectorState.LOADING_OR_GENERATING
                    && gate != null
                    && gate.inFlight()) {
                gate.complete(inner.requestIds.get(inner.requestIds.size() - 1));
                director.onTick(snapshot);
            }
            if (audio.playing()) {
                starts++;
                if (starts == MATCHING_STARTS) {
                    break;
                }
                if (gate != null && gate.inFlight()) {
                    gate.complete(inner.requestIds.get(inner.requestIds.size() - 1));
                }
                audio.finish();
                director.onTick(snapshot);
                clock.advance(5_000L);
                director.onTick(snapshot);
            } else {
                clock.advance(1_000L);
                director.onTick(snapshot);
            }
        }
        assertEquals(MATCHING_STARTS, starts);
        return inner.requests.size();
    }

    private static void assertBackgroundRollsMatch(int rung, int effective, int rollAgainst) {
        Harness harness = Harness.available(effective);
        boolean[] shouldSend = expectedBackgroundSends(rollAgainst, 20);
        int sent = 0;
        for (int i = 0; i < 20; i++) {
            harness.match(true, rung);
            harness.gate.noteTrackStarted();
            harness.gate.complete(harness.lastRequestId());
            harness.gate.requestAsync(sampleRequest(), "rung-" + rung + "-" + i);
            if (shouldSend[i]) {
                sent++;
                assertEquals(sent, harness.inner.requests.size());
                assertEquals("rung-" + rung + "-" + i, harness.inner.requestIds.get(sent - 1));
            } else {
                assertEquals(sent, harness.inner.requests.size());
            }
        }
        if (rollAgainst < 100) {
            assertTrue(sent > 0);
            assertTrue(sent < 20);
        } else {
            assertEquals(20, sent);
        }
    }

    private static boolean[] expectedBackgroundSends(int frequency, int attempts) {
        Random expected = seeded(GATE_SEED);
        boolean[] sends = new boolean[attempts];
        for (int i = 0; i < attempts; i++) {
            sends[i] = expected.nextInt(100) < frequency;
        }
        return sends;
    }

    private static Random seeded(long seed) {
        return new Random(seed);
    }

    private static TrackRequest sampleRequest() {
        ContextFingerprint context = new ContextFingerprint(
                "overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
        return new TrackRequest(context, TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static ContextSnapshot plains() {
        return new ContextSnapshot(
                "session-1",
                "overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                64,
                15,
                true,
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                20.0f,
                -1L,
                -1L,
                0,
                Double.POSITIVE_INFINITY,
                false,
                false,
                List.of(),
                true,
                false);
    }

    private static final class Harness {
        final FakeGeneration inner = new FakeGeneration();
        final MutableMatch match = new MutableMatch();
        final AtomicInteger frequency = new AtomicInteger();
        final GenerationBudgetGate gate;

        private Harness(int frequency) {
            this.frequency.set(frequency);
            inner.availability = GenerationAvailability.AVAILABLE;
            gate = new GenerationBudgetGate(
                    inner,
                    seeded(GATE_SEED),
                    this.frequency::get,
                    match);
        }

        static Harness available(int frequency) {
            return new Harness(frequency);
        }

        void match(boolean playable) {
            match(playable, playable ? 1 : 0);
        }

        void match(boolean playable, int rung) {
            match.playable = playable;
            match.rung = playable ? OptionalInt.of(rung) : OptionalInt.empty();
        }

        String lastRequestId() {
            if (inner.requestIds.isEmpty()) {
                return null;
            }
            return inner.requestIds.get(inner.requestIds.size() - 1);
        }
    }

    private static final class MutableMatch implements PlayableMatchSignal {
        boolean playable = true;
        OptionalInt rung = OptionalInt.of(1);

        @Override
        public boolean lastSelectHadPlayableMatch() {
            return playable;
        }

        @Override
        public OptionalInt lastSelectionRung() {
            return rung;
        }
    }

    private static final class FakeGeneration implements GenerationPort {
        GenerationAvailability availability = GenerationAvailability.UNAVAILABLE;
        final List<TrackRequest> requests = new ArrayList<>();
        final List<String> requestIds = new ArrayList<>();
        final List<String> cancelled = new ArrayList<>();

        @Override
        public GenerationAvailability availability() {
            return availability;
        }

        @Override
        public void requestAsync(TrackRequest request, String requestId) {
            requests.add(request);
            requestIds.add(requestId);
        }

        @Override
        public void cancel(String requestId) {
            cancelled.add(requestId);
        }
    }

    private static final class CountingLibrary implements TrackLibraryPort {
        boolean matchAvailable;
        int reportedRung = 1;
        int selectCount;
        final List<String> played = new ArrayList<>();
        final List<TrackRequest> requests = new ArrayList<>();
        private OptionalInt lastRung = OptionalInt.empty();
        private int nextId = 1;

        CountingLibrary(boolean matchAvailable) {
            this.matchAvailable = matchAvailable;
        }

        @Override
        public Optional<LibraryTrack> select(TrackRequest request) {
            selectCount++;
            requests.add(request);
            if (!matchAvailable) {
                lastRung = OptionalInt.empty();
                return Optional.empty();
            }
            lastRung = OptionalInt.of(reportedRung);
            String id = "track-" + nextId++;
            return Optional.of(new LibraryTrack(
                    id,
                    Path.of("fake", id + ".ogg"),
                    105_000L,
                    TrackLengthBucket.MEDIUM,
                    null,
                    false,
                    true));
        }

        @Override
        public OptionalInt lastSelectionRung() {
            return lastRung;
        }

        @Override
        public void recordPlayed(String trackId) {
            played.add(trackId);
        }

        @Override
        public void markUnplayable(String trackId) {
            // Session-local fake; nothing to persist.
        }
    }

    private static final class FakeAudio implements AudioPlaybackPort {
        private PlaybackListener listener;
        private String currentTrackId;

        boolean playing() {
            return currentTrackId != null;
        }

        void finish() {
            if (currentTrackId == null) {
                return;
            }
            String ended = currentTrackId;
            currentTrackId = null;
            if (listener != null) {
                listener.onPlaybackEnded(ended, PlaybackEndReason.FINISHED);
            }
        }

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            currentTrackId = track.id();
            if (listener != null) {
                listener.onPlaybackStarted(track.id());
            }
        }

        @Override
        public void setLooping(boolean loop) {
            // Fake playback ignores loop changes.
        }

        @Override
        public void setPaused(boolean paused) {
            // Fake playback ignores pause.
        }

        @Override
        public void setDucked(boolean ducked) {
            // Fake playback ignores ducking.
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            finish();
        }

        @Override
        public void stopAll(FadeReason reason) {
            finish();
        }

        @Override
        public PlaybackSnapshot snapshot() {
            return new PlaybackSnapshot(currentTrackId != null, false, currentTrackId, 0L);
        }

        @Override
        public void setListener(PlaybackListener listener) {
            this.listener = listener;
        }
    }

    private static final class FakeClock extends Clock {
        private long millis;

        void advance(long deltaMillis) {
            millis += deltaMillis;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis);
        }

        @Override
        public long millis() {
            return millis;
        }
    }
}
