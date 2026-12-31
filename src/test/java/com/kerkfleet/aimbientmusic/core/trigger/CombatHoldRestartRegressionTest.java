package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;

/**
 * Fake-clock regression for combat resume during the 15 s minimum-play hold.
 * Combat music starts, combat ends and is held, then a cancel event resumes
 * combat before the floor.
 */
class CombatHoldRestartRegressionTest {

    private static final long SEED = 59L;
    private static final long HOLD_AT_MILLIS = 2_000L;
    private static final long RESUME_AT_MILLIS = 10_000L;
    private static final long PLAYTEST_END_MILLIS = 31_000L;

    @Test
    @DisplayName("Regression: combat resume during the 15 s hold keeps the same looping track")
    void combatResumeDuringHoldKeepsSameLoopingTrack() {
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            DirectorHarness harness = playingGeneratedCombat();
            String track = harness.audio.currentTrackId;
            int plays = harness.audio.plays.size();
            int generations = harness.generation.requests.size();
            TransitionMode startMode = harness.audio.lastOptions().transition();
            int crossfadesBeforeResume = count(logs, "Playback crossfade");

            enterHold(harness);
            harness.observe(cancelResume(harness));
            assertSameTrackStillLooping(harness, track, plays, generations, startMode);
            assertEquals(crossfadesBeforeResume, count(logs, "Playback crossfade"), logs.joined());

            harness.audio.wrapOnce();
            harness.observe(combatMusic());
            assertEquals(track, harness.audio.currentTrackId);
            assertEquals(1, harness.audio.completedLoops);
            assertEquals(plays, harness.audio.plays.size());
            assertTrue(harness.director.looping());

            long remaining = PLAYTEST_END_MILLIS - harness.director.combatPlayElapsedMillis();
            if (remaining > 0L) {
                harness.hold(combatMusic(), remaining);
            }

            assertSameTrackStillLooping(harness, track, plays, generations, startMode);
            assertEquals(crossfadesBeforeResume, count(logs, "Playback crossfade"), logs.joined());
            assertTrue(harness.director.combatPlayElapsedMillis() >= PLAYTEST_END_MILLIS);
            assertEquals(1, harness.audio.completedLoops);
            assertTrue(harness.director.combatPlayElapsedMillis()
                    > DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS);
        }
    }

    @Test
    @DisplayName("Counting aggro during the hold keeps the same track with no new generation")
    void countingAggroDuringHoldKeepsSameTrack() {
        DirectorHarness harness = playingGeneratedCombat();
        String track = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();
        int generations = harness.generation.requests.size();
        TransitionMode startMode = harness.audio.lastOptions().transition();

        enterHold(harness);
        harness.observe(countingAggro());
        assertSameTrackStillLooping(harness, track, plays, generations, startMode);
        harness.hold(countingAggro(), 6_000L);
        assertSameTrackStillLooping(harness, track, plays, generations, startMode);
    }

    @Test
    @DisplayName("Combat damage during the hold keeps the same track with no new generation")
    void combatDamageDuringHoldKeepsSameTrack() {
        DirectorHarness harness = playingGeneratedCombat();
        String track = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();
        int generations = harness.generation.requests.size();
        TransitionMode startMode = harness.audio.lastOptions().transition();

        enterHold(harness);
        harness.observe(damageOnlyResume(harness));
        assertSameTrackStillLooping(harness, track, plays, generations, startMode);
        harness.hold(combatMusic(), 6_000L);
        assertSameTrackStillLooping(harness, track, plays, generations, startMode);
    }

    private static void enterHold(DirectorHarness harness) {
        harness.hold(combatMusic(), HOLD_AT_MILLIS);
        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.fades.isEmpty());
        assertFalse(harness.director.looping());
        assertTrue(harness.director.combatPlayElapsedMillis()
                < DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS);

        long untilResume = RESUME_AT_MILLIS - harness.director.combatPlayElapsedMillis();
        if (untilResume > 0L) {
            harness.hold(Snapshots.plains(), untilResume);
        }
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.fades.isEmpty());
        assertTrue(harness.director.combatPlayElapsedMillis()
                < DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS);
    }

    private static void assertSameTrackStillLooping(
            DirectorHarness harness,
            String track,
            int plays,
            int generations,
            TransitionMode startMode) {
        assertEquals(track, harness.audio.currentTrackId);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(startMode, harness.audio.lastOptions().transition());
        assertTrue(harness.audio.fades.isEmpty());
        assertTrue(harness.director.looping());
        assertTrue(harness.audio.looping);
        assertEquals(generations, harness.generation.requests.size());
    }

    private static DirectorHarness playingGeneratedCombat() {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS));
        harness.finishWarmup();
        harness.completeEntryDelay();
        harness.generation.availability = GenerationAvailability.AVAILABLE;
        harness.library.matchAvailable = false;
        harness.observe(combatMusic());
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        assertEquals(1, harness.generation.requests.size());
        harness.library.matchAvailable = true;
        harness.library.setNextTrack(
                FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "generated-combat"));
        harness.observe(combatMusic());
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertEquals("generated-combat", harness.audio.currentTrackId);
        assertTrue(harness.director.looping());
        return harness;
    }

    private static ContextSnapshot combatMusic() {
        return Snapshots.builder().combatMusic().hostileNearby().build();
    }

    private static ContextSnapshot countingAggro() {
        return Snapshots.builder().countingAggroMobs(1).hostileNearby().build();
    }

    private static ContextSnapshot cancelResume(DirectorHarness harness) {
        return Snapshots.builder()
                .countingAggroMobs(1)
                .hostileNearby()
                .lastDamageTakenMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot damageOnlyResume(DirectorHarness harness) {
        return Snapshots.builder()
                .nearbyHostilesWithoutAggro(1, 8.0)
                .lastDamageDealtMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
    }

    private static int count(LogCapture logs, String needle) {
        int matches = 0;
        for (String message : logs.messages()) {
            if (message.contains(needle)) {
                matches++;
            }
        }
        return matches;
    }
}
