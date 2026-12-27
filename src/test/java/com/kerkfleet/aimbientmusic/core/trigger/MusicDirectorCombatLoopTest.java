package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Fake-clock tests for combat and boss looping, rotation, floor, and cooldowns.
 */
class MusicDirectorCombatLoopTest {

    private static final long SEED = 8L;
    private static final long COMBAT_BREATHER_MILLIS =
            DirectorSettings.DEFAULT_FADE_OUT_MILLIS + MusicDirector.COMBAT_LOOP_BREATHER_MILLIS;
    private static final long BOSS_BREATHER_MILLIS =
            DirectorSettings.DEFAULT_FADE_OUT_MILLIS + MusicDirector.BOSS_LOOP_BREATHER_MILLIS;
    /** Crossfade overlap plus leading and trailing silence-trim caps. */
    private static final long PRODUCTION_LOOP_SHORTEN_MILLIS = 1_750L + 2_000L + 2_000L;

    @Test
    @DisplayName("Combat requests use loop true and 0 s cooldown between tracks")
    void combatLoopsWithZeroCooldown() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        enterCombat(harness);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.director.looping());
        assertTrue(harness.audio.lastOptions().loop());
        assertEquals(0L, harness.director.entryDelayDurationMillis());

        int plays = harness.audio.plays.size();
        harness.audio.finishCurrent();
        harness.observe(combatSnapshot(harness));
        harness.completeEntryDelay();
        assertEquals(plays + 1, harness.audio.plays.size());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.lastOptions().loop());
    }

    @Test
    @DisplayName("Boss requests use loop true")
    void bossRequestsLoop() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        ContextSnapshot boss = Snapshots.builder().bossBarVisible(true).build();
        harness.observe(boss);
        harness.hold(boss, 5_000L);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.lastOptions().loop());
        assertTrue(harness.director.looping());
    }

    @Test
    @DisplayName("After combat exit looping clears and a normal cooldown follows")
    void combatExitClearsLoopAndStartsCooldown() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        enterCombat(harness);
        harness.completeEntryDelay();
        assertTrue(harness.director.looping());

        ContextSnapshot quiet = Snapshots.plains();
        harness.hold(quiet, 8_000L);
        assertFalse(harness.director.looping());
        assertFalse(harness.audio.looping);

        if (harness.director.state() == MusicDirectorState.PLAYING) {
            harness.finishCurrentTrack();
        }
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertTrue(harness.director.cooldownDurationMillis() > 0L);
    }

    @Test
    @DisplayName("Combat caps at 3 full loops, waits the breather, and prefers another saved track")
    void combatCapsAtThreeLoopsAndPrefersSavedTrack() {
        DirectorHarness harness = combatHarness(SEED);
        LibraryTrack first = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "combat-a");
        LibraryTrack second = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "combat-b");
        harness.library.pinTrackWithAlternate(first, second);
        harness.generation.availability = GenerationAvailability.AVAILABLE;
        harness.director.updateSettings(DirectorSettings.defaults().withGenerationFrequency(100));
        enterCombat(harness);
        harness.completeEntryDelay();
        assertEquals("combat-a", harness.audio.currentTrackId);
        int generationRequests = harness.generation.requests.size();

        finishLoop(harness, true);
        finishLoop(harness, true);
        assertEquals("combat-a", harness.audio.currentTrackId);
        harness.audio.finishCurrent();
        holdCombat(harness, 1_000L);
        assertTrue(harness.audio.currentTrackId == null || harness.audio.fades.size() >= 1);
        holdCombat(harness, COMBAT_BREATHER_MILLIS);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("combat-b", harness.audio.currentTrackId);
        assertEquals(generationRequests, harness.generation.requests.size());
        assertEquals(PlaybackPriority.COMBAT, lastPriority(harness));
    }

    @Test
    @DisplayName("Boss caps at 3 full loops, waits the breather, and prefers another saved track")
    void bossCapsAtThreeLoopsAndPrefersSavedTrack() {
        DirectorHarness harness = combatHarness(SEED + 1);
        LibraryTrack first = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "boss-a");
        LibraryTrack second = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "boss-b");
        harness.library.pinTrackWithAlternate(first, second);
        harness.generation.availability = GenerationAvailability.AVAILABLE;
        enterBoss(harness);
        harness.completeEntryDelay();
        assertEquals("boss-a", harness.audio.currentTrackId);
        int generationRequests = harness.generation.requests.size();

        finishLoop(harness, false);
        finishLoop(harness, false);
        harness.audio.finishCurrent();
        holdBoss(harness, 1_000L);
        holdBoss(harness, BOSS_BREATHER_MILLIS);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("boss-b", harness.audio.currentTrackId);
        assertEquals(generationRequests, harness.generation.requests.size());
        assertEquals(PlaybackPriority.BOSS, lastPriority(harness));
    }

    @Test
    @DisplayName("Combat snapshot wraps stop looping at the cap and rotate to another saved track")
    void combatSnapshotWrapsCapAndRotate() {
        DirectorHarness harness = combatHarness(SEED + 8);
        LibraryTrack first = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "combat-wrap-a");
        LibraryTrack second = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "combat-wrap-b");
        harness.library.pinTrackWithAlternate(first, second);
        harness.generation.availability = GenerationAvailability.AVAILABLE;
        harness.director.updateSettings(DirectorSettings.defaults().withGenerationFrequency(100));
        enterCombat(harness);
        harness.completeEntryDelay();
        assertEquals("combat-wrap-a", harness.audio.currentTrackId);
        assertTrue(harness.director.looping());
        int generationRequests = harness.generation.requests.size();

        wrapAndHoldCombat(harness);
        assertEquals(1, harness.audio.completedLoops);
        assertTrue(harness.director.looping());
        assertTrue(harness.audio.looping);
        assertEquals("combat-wrap-a", harness.audio.currentTrackId);

        wrapAndHoldCombat(harness);
        assertEquals(2, harness.audio.completedLoops);
        assertFalse(harness.director.looping());
        assertFalse(harness.audio.looping);
        assertEquals("combat-wrap-a", harness.audio.currentTrackId);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());

        harness.audio.finishCurrent();
        holdCombat(harness, 1_000L);
        holdCombat(harness, COMBAT_BREATHER_MILLIS);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("combat-wrap-b", harness.audio.currentTrackId);
        assertEquals(generationRequests, harness.generation.requests.size());
        assertEquals(PlaybackPriority.COMBAT, lastPriority(harness));
    }

    @Test
    @DisplayName("Boss snapshot wraps stop looping at the cap and rotate to another saved track")
    void bossSnapshotWrapsCapAndRotate() {
        DirectorHarness harness = combatHarness(SEED + 9);
        LibraryTrack first = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "boss-wrap-a");
        LibraryTrack second = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "boss-wrap-b");
        harness.library.pinTrackWithAlternate(first, second);
        harness.generation.availability = GenerationAvailability.AVAILABLE;
        enterBoss(harness);
        harness.completeEntryDelay();
        assertEquals("boss-wrap-a", harness.audio.currentTrackId);
        assertTrue(harness.director.looping());
        int generationRequests = harness.generation.requests.size();

        wrapAndHoldBoss(harness);
        assertEquals(1, harness.audio.completedLoops);
        assertTrue(harness.director.looping());

        wrapAndHoldBoss(harness);
        assertEquals(2, harness.audio.completedLoops);
        assertFalse(harness.director.looping());
        assertFalse(harness.audio.looping);
        assertEquals("boss-wrap-a", harness.audio.currentTrackId);

        harness.audio.finishCurrent();
        holdBoss(harness, 1_000L);
        holdBoss(harness, BOSS_BREATHER_MILLIS);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("boss-wrap-b", harness.audio.currentTrackId);
        assertEquals(generationRequests, harness.generation.requests.size());
        assertEquals(PlaybackPriority.BOSS, lastPriority(harness));
    }

    @Test
    @DisplayName("Combat loop-cap fade starts on live loop 3 audio and leaves only the short breather")
    void combatLoopCapFadeStartsOnLiveAudioBeforeLoopThreeEnds() {
        DirectorHarness harness = combatHarness(SEED + 10);
        LibraryTrack first = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "combat-fade-a");
        LibraryTrack second = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "combat-fade-b");
        harness.library.pinTrackWithAlternate(first, second);
        enterCombat(harness);
        harness.completeEntryDelay();
        wrapAndHoldCombat(harness);
        wrapAndHoldCombat(harness);
        assertFalse(harness.director.looping());
        assertEquals("combat-fade-a", harness.audio.currentTrackId);
        assertTrue(harness.audio.fades.isEmpty());

        long fadeLeadIn = first.durationMillis() - DirectorSettings.DEFAULT_FADE_OUT_MILLIS;
        holdCombat(harness, fadeLeadIn - 1_000L);
        assertTrue(harness.audio.fades.isEmpty(), "fade must wait until the last fade window");
        assertEquals("combat-fade-a", harness.audio.currentTrackId);

        holdCombat(harness, 1_000L);
        assertEquals(1, harness.audio.fades.size());
        assertTrue(harness.audio.lastFadeWhilePlaying,
                "loop 3 must still be playing when the rotation fade starts");
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, harness.audio.fades.get(0).fadeMillis());

        holdCombat(harness, DirectorSettings.DEFAULT_FADE_OUT_MILLIS);
        int playsAfterFade = harness.audio.plays.size();
        holdCombat(harness, MusicDirector.COMBAT_LOOP_BREATHER_MILLIS - 1_000L);
        assertEquals(playsAfterFade, harness.audio.plays.size());
        holdCombat(harness, 2_000L);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("combat-fade-b", harness.audio.currentTrackId);
    }

    @Test
    @DisplayName("Boss loop-cap fade starts on live loop 3 audio and leaves only the short breather")
    void bossLoopCapFadeStartsOnLiveAudioBeforeLoopThreeEnds() {
        DirectorHarness harness = combatHarness(SEED + 11);
        LibraryTrack first = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "boss-fade-a");
        LibraryTrack second = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "boss-fade-b");
        harness.library.pinTrackWithAlternate(first, second);
        enterBoss(harness);
        harness.completeEntryDelay();
        wrapAndHoldBoss(harness);
        wrapAndHoldBoss(harness);
        assertFalse(harness.director.looping());
        assertEquals("boss-fade-a", harness.audio.currentTrackId);
        assertTrue(harness.audio.fades.isEmpty());

        long fadeLeadIn = first.durationMillis() - DirectorSettings.DEFAULT_FADE_OUT_MILLIS;
        holdBoss(harness, fadeLeadIn - 1_000L);
        assertTrue(harness.audio.fades.isEmpty(), "fade must wait until the last fade window");
        assertEquals("boss-fade-a", harness.audio.currentTrackId);

        holdBoss(harness, 1_000L);
        assertEquals(1, harness.audio.fades.size());
        assertTrue(harness.audio.lastFadeWhilePlaying,
                "loop 3 must still be playing when the rotation fade starts");
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, harness.audio.fades.get(0).fadeMillis());

        holdBoss(harness, DirectorSettings.DEFAULT_FADE_OUT_MILLIS);
        int playsAfterFade = harness.audio.plays.size();
        holdBoss(harness, MusicDirector.BOSS_LOOP_BREATHER_MILLIS - 1_000L);
        assertEquals(playsAfterFade, harness.audio.plays.size());
        holdBoss(harness, 2_000L);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("boss-fade-b", harness.audio.currentTrackId);
    }

    @Test
    @DisplayName("Combat loop-cap fade waits for the last window when snapshot position is absolute")
    void combatLoopCapFadeUsesAbsoluteSnapshotPositionOnLastLoop() {
        DirectorHarness harness = combatHarness(SEED + 12);
        LibraryTrack first = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "combat-abs-a");
        LibraryTrack second = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "combat-abs-b");
        harness.library.pinTrackWithAlternate(first, second);
        enterCombat(harness);
        harness.completeEntryDelay();
        wrapAndHoldCombat(harness);
        wrapAndHoldCombat(harness);
        long duration = first.durationMillis();
        harness.audio.setAbsolutePositionMillis(2L * duration);
        holdCombat(harness, 1_000L);
        assertFalse(harness.director.looping());
        assertEquals(2, harness.audio.completedLoops);
        assertTrue(harness.audio.fades.isEmpty(),
                "absolute position near 2x duration is the start of loop 3, not the end");
        assertEquals("combat-abs-a", harness.audio.currentTrackId);

        holdCombatAdvancingAbsolutePosition(harness, duration - DirectorSettings.DEFAULT_FADE_OUT_MILLIS - 2_000L);
        assertTrue(harness.audio.fades.isEmpty(), "fade must wait until the last fade window");
        assertEquals("combat-abs-a", harness.audio.currentTrackId);

        holdCombatAdvancingAbsolutePosition(harness, 1_000L);
        assertEquals(1, harness.audio.fades.size());
        assertTrue(harness.audio.lastFadeWhilePlaying,
                "loop 3 must still be playing when the rotation fade starts");

        holdCombat(harness, DirectorSettings.DEFAULT_FADE_OUT_MILLIS);
        int playsAfterFade = harness.audio.plays.size();
        holdCombat(harness, MusicDirector.COMBAT_LOOP_BREATHER_MILLIS - 1_000L);
        assertEquals(playsAfterFade, harness.audio.plays.size());
        holdCombat(harness, 2_000L);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("combat-abs-b", harness.audio.currentTrackId);
    }

    @Test
    @DisplayName("Combat loop-cap fade starts before a shortened last loop ends")
    void combatLoopCapFadeStartsBeforeShortenedLastLoopEnds() {
        DirectorHarness harness = combatHarness(SEED + 13);
        LibraryTrack first = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "combat-short-a");
        LibraryTrack second = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "combat-short-b");
        harness.library.pinTrackWithAlternate(first, second);
        enterCombat(harness);
        harness.completeEntryDelay();

        long duration = first.durationMillis();
        long loopPeriod = duration - PRODUCTION_LOOP_SHORTEN_MILLIS;
        playShortenedLoop(harness, loopPeriod);
        playShortenedLoop(harness, loopPeriod);
        harness.audio.setAbsolutePositionMillis(800L);
        holdCombat(harness, 1_000L);
        assertFalse(harness.director.looping());
        assertEquals(2, harness.audio.completedLoops);

        harness.audio.setAbsolutePositionMillis(2L * loopPeriod);
        holdCombat(harness, 1_000L);
        assertTrue(harness.audio.fades.isEmpty(), "fade must not start at the beginning of shortened loop 3");
        assertEquals("combat-short-a", harness.audio.currentTrackId);

        holdCombatAdvancingAbsolutePosition(harness, loopPeriod - DirectorSettings.DEFAULT_FADE_OUT_MILLIS - 3_000L);
        assertEquals("combat-short-a", harness.audio.currentTrackId);
        holdCombatAdvancingAbsolutePosition(harness, 1_000L);
        assertEquals(1, harness.audio.fades.size(),
                "fade must start on live audio before the shortened last loop ends");
        assertTrue(harness.audio.lastFadeWhilePlaying,
                "loop 3 must still be playing when the rotation fade starts");

        holdCombat(harness, DirectorSettings.DEFAULT_FADE_OUT_MILLIS);
        int playsAfterFade = harness.audio.plays.size();
        holdCombat(harness, MusicDirector.COMBAT_LOOP_BREATHER_MILLIS - 1_000L);
        assertEquals(playsAfterFade, harness.audio.plays.size());
        holdCombat(harness, 2_000L);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("combat-short-b", harness.audio.currentTrackId);
    }

    @Test
    @DisplayName("Combat and boss loop 3 play in full when wrap ticks keep cumulative playback position")
    void combatAndBossLoopThreePlayInFullWhenWrapTickKeepsCumulativePosition() {
        assertLoopThreePlaysInFullWhenWrapTickKeepsCumulativePosition(true, SEED + 14);
        assertLoopThreePlaysInFullWhenWrapTickKeepsCumulativePosition(false, SEED + 15);
    }

    @Test
    @DisplayName("Combat and boss loop 3 play in full when saved duration is missing and loop length is observed")
    void combatAndBossLoopThreePlayInFullWhenSavedDurationIsMissing() {
        assertLoopThreePlaysInFullWhenSavedDurationIsMissing(true, SEED + 16);
        assertLoopThreePlaysInFullWhenSavedDurationIsMissing(false, SEED + 17);
    }

    @Test
    @DisplayName("Combat and boss loop 3 ignore a small streaming-buffer position and fade from wrap clock time")
    void combatAndBossLoopThreeFadeFromWrapClockWhenStreamingPositionStaysSmall() {
        assertLoopThreeFadesFromWrapClockWhenStreamingPositionStaysSmall(true, 0L, SEED + 18);
        assertLoopThreeFadesFromWrapClockWhenStreamingPositionStaysSmall(false, 0L, SEED + 19);
        assertLoopThreeFadesFromWrapClockWhenStreamingPositionStaysSmall(true, 60_000L, SEED + 20);
        assertLoopThreeFadesFromWrapClockWhenStreamingPositionStaysSmall(false, 60_000L, SEED + 21);
    }

    @Test
    @DisplayName("A single saved combat track replays after the breather when generation is unavailable")
    void singleSavedCombatTrackReplaysAfterBreather() {
        DirectorHarness harness = combatHarness(SEED + 2);
        harness.library.pinTrack(FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "only-combat"));
        harness.generation.availability = GenerationAvailability.UNAVAILABLE;
        enterCombat(harness);
        harness.completeEntryDelay();

        finishLoop(harness, true);
        finishLoop(harness, true);
        harness.audio.finishCurrent();
        holdCombat(harness, 1_000L);
        holdCombat(harness, COMBAT_BREATHER_MILLIS);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals("only-combat", harness.audio.currentTrackId);
        assertTrue(harness.generation.requests.isEmpty());
    }

    @Test
    @DisplayName("Combat keeps playing through the 25 s floor when a skirmish ends at 5 s")
    void combatMinPlayFloorHoldsAfterShortSkirmish() {
        DirectorHarness harness = combatHarness(SEED + 3);
        enterCombat(harness);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());

        holdCombat(harness, 5_000L);
        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertTrue(harness.audio.fades.isEmpty());

        long remaining = DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS
                - harness.director.combatPlayElapsedMillis();
        if (remaining > 0L) {
            harness.hold(Snapshots.plains(), remaining);
        }
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertEquals(1, harness.audio.fades.size());
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, harness.audio.fades.get(0).fadeMillis());
    }

    @Test
    @DisplayName("Post-combat cooldown blocks a rapid non-boss combat re-trigger")
    void postCombatCooldownBlocksRapidRetrigger() {
        DirectorHarness harness = combatHarness(SEED + 4);
        enterCombat(harness);
        harness.completeEntryDelay();
        holdCombat(harness, DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS);
        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        if (harness.director.state() == MusicDirectorState.PLAYING) {
            harness.hold(Snapshots.plains(), DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS);
        }
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        int plays = harness.audio.plays.size();

        enterCombat(harness);
        holdCombat(harness, 5_000L);
        assertEquals(plays, harness.audio.plays.size());
        assertTrue(harness.audio.currentTrackId == null
                || harness.director.currentPriority() != PlaybackPriority.COMBAT);

        harness.hold(Snapshots.plains(), DirectorSettings.DEFAULT_COMBAT_REENTRY_COOLDOWN_MILLIS);
        enterCombat(harness);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
    }

    @Test
    @DisplayName("Continuous combat past 7 min finishes the active loop and enters the 150 s breather")
    void marathonStretchFinishesLoopThenBreather() {
        DirectorHarness harness = combatHarness(SEED + 5);
        enterCombat(harness);
        harness.completeEntryDelay();
        String playing = harness.audio.currentTrackId;
        holdCombat(harness, DirectorSettings.DEFAULT_COMBAT_MARATHON_MILLIS);
        assertEquals(playing, harness.audio.currentTrackId);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());

        harness.audio.finishCurrent();
        holdCombat(harness, 1_000L);
        assertTrue(harness.audio.fades.size() >= 1);
        int plays = harness.audio.plays.size();
        holdCombat(harness, DirectorSettings.DEFAULT_COMBAT_MARATHON_BREATHER_MILLIS - 1_000L);
        assertEquals(plays, harness.audio.plays.size());

        holdCombat(harness, 2_000L);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
    }

    @Test
    @DisplayName("Boss bypasses post-combat and marathon combat cooldowns")
    void bossBypassesCombatCooldowns() {
        DirectorHarness harness = combatHarness(SEED + 6);
        enterCombat(harness);
        harness.completeEntryDelay();
        holdCombat(harness, DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS);
        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        if (harness.director.state() == MusicDirectorState.PLAYING) {
            harness.hold(Snapshots.plains(), DirectorSettings.DEFAULT_COMBAT_MIN_PLAY_MILLIS);
        }
        int playsAfterCooldown = harness.audio.plays.size();
        enterCombat(harness);
        holdCombat(harness, 3_000L);
        assertEquals(playsAfterCooldown, harness.audio.plays.size());

        enterBoss(harness);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.BOSS, harness.director.currentPriority());

        DirectorHarness marathon = combatHarness(SEED + 7);
        enterCombat(marathon);
        marathon.completeEntryDelay();
        holdCombat(marathon, DirectorSettings.DEFAULT_COMBAT_MARATHON_MILLIS);
        marathon.audio.finishCurrent();
        holdCombat(marathon, 1_000L);
        enterBoss(marathon);
        marathon.completeEntryDelay();
        assertEquals(PlaybackPriority.BOSS, marathon.director.currentPriority());
        assertEquals(MusicDirectorState.PLAYING, marathon.director.state());
    }

    private static DirectorHarness combatHarness(long seed) {
        DirectorHarness harness = new DirectorHarness(seed);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        return harness;
    }

    private static void assertLoopThreePlaysInFullWhenWrapTickKeepsCumulativePosition(
            boolean combat, long seed) {
        DirectorHarness harness = combatHarness(seed);
        String firstId = combat ? "combat-cumul-a" : "boss-cumul-a";
        String secondId = combat ? "combat-cumul-b" : "boss-cumul-b";
        LibraryTrack first = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, firstId);
        LibraryTrack second = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, secondId);
        harness.library.pinTrackWithAlternate(first, second);
        if (combat) {
            enterCombat(harness);
        } else {
            enterBoss(harness);
        }
        harness.completeEntryDelay();

        long duration = first.durationMillis();
        playLoopLeavingCumulativeEnd(harness, duration, combat);
        playLoopLeavingCumulativeEnd(harness, duration, combat);
        assertEquals(2, harness.audio.completedLoops);
        assertFalse(harness.director.looping());
        assertEquals(firstId, harness.audio.currentTrackId);
        assertEquals(duration, harness.audio.positionMillis,
                "wrap must leave playback position at the previous loop end");

        // Production wrap tick: completedLoops is already 2 while position can still
        // sit at the previous loop end, then report cumulative frames from the start.
        holdLane(harness, combat, 1_000L);
        assertTrue(harness.audio.fades.isEmpty(),
                "fade must not start on the completed=2 wrap tick when position is still near the loop end");
        assertEquals(firstId, harness.audio.currentTrackId);

        harness.audio.setAbsolutePositionMillis(2L * duration);
        holdLane(harness, combat, 1_000L);
        assertTrue(harness.audio.fades.isEmpty(),
                "fade must not start at the beginning of loop 3 when position is cumulative");
        assertEquals(firstId, harness.audio.currentTrackId);

        holdLaneAdvancingAbsolutePosition(
                harness, combat, duration - DirectorSettings.DEFAULT_FADE_OUT_MILLIS - 3_000L);
        assertTrue(harness.audio.fades.isEmpty(), "fade must wait until the last fade window of loop 3");
        assertEquals(firstId, harness.audio.currentTrackId);

        holdLaneAdvancingAbsolutePosition(harness, combat, 1_000L);
        assertEquals(1, harness.audio.fades.size());
        assertTrue(harness.audio.lastFadeWhilePlaying,
                "loop 3 must still be playing when the rotation fade starts");
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, harness.audio.fades.get(0).fadeMillis());

        holdLane(harness, combat, DirectorSettings.DEFAULT_FADE_OUT_MILLIS);
        int playsAfterFade = harness.audio.plays.size();
        long breather = combat
                ? MusicDirector.COMBAT_LOOP_BREATHER_MILLIS
                : MusicDirector.BOSS_LOOP_BREATHER_MILLIS;
        holdLane(harness, combat, breather - 1_000L);
        assertEquals(playsAfterFade, harness.audio.plays.size());
        holdLane(harness, combat, 2_000L);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(secondId, harness.audio.currentTrackId);
    }

    private static void assertLoopThreePlaysInFullWhenSavedDurationIsMissing(
            boolean combat, long seed) {
        DirectorHarness harness = combatHarness(seed);
        String firstId = combat ? "combat-nodur-a" : "boss-nodur-a";
        String secondId = combat ? "combat-nodur-b" : "boss-nodur-b";
        long loopPeriod = 105_000L;
        LibraryTrack first = trackWithDuration(firstId, 0L);
        LibraryTrack second = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, secondId);
        harness.library.pinTrackWithAlternate(first, second);
        if (combat) {
            enterCombat(harness);
        } else {
            enterBoss(harness);
        }
        harness.completeEntryDelay();
        assertEquals(0L, first.durationMillis());
        assertEquals(firstId, harness.audio.currentTrackId);

        playUnknownDurationLoop(harness, loopPeriod, combat);
        playUnknownDurationLoop(harness, loopPeriod, combat);
        assertTrue(harness.audio.fades.isEmpty(),
                "fade must not start on the completed=2 wrap tick when saved duration is missing");
        assertEquals(firstId, harness.audio.currentTrackId);
        assertEquals(2, harness.audio.completedLoops);
        assertFalse(harness.director.looping());
        assertEquals(loopPeriod, harness.audio.positionMillis,
                "wrap must leave playback position at the previous loop end");

        harness.audio.setAbsolutePositionMillis(0L);
        holdLaneAdvancingAbsolutePosition(harness, combat, 1_000L);
        assertTrue(harness.audio.fades.isEmpty(),
                "fade must not start at the beginning of loop 3 when saved duration is missing");
        assertEquals(firstId, harness.audio.currentTrackId);

        holdLaneAdvancingAbsolutePosition(
                harness, combat, loopPeriod - DirectorSettings.DEFAULT_FADE_OUT_MILLIS - 2_000L);
        assertTrue(harness.audio.fades.isEmpty(), "fade must wait until the last fade window of loop 3");
        assertEquals(firstId, harness.audio.currentTrackId);

        holdLaneAdvancingAbsolutePosition(harness, combat, 1_000L);
        assertEquals(1, harness.audio.fades.size());
        assertTrue(harness.audio.lastFadeWhilePlaying,
                "loop 3 must still be playing when the rotation fade starts");
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, harness.audio.fades.get(0).fadeMillis());

        holdLane(harness, combat, DirectorSettings.DEFAULT_FADE_OUT_MILLIS);
        int playsAfterFade = harness.audio.plays.size();
        long breather = combat
                ? MusicDirector.COMBAT_LOOP_BREATHER_MILLIS
                : MusicDirector.BOSS_LOOP_BREATHER_MILLIS;
        holdLane(harness, combat, breather - 1_000L);
        assertEquals(playsAfterFade, harness.audio.plays.size());
        holdLane(harness, combat, 2_000L);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(secondId, harness.audio.currentTrackId);
    }

    private static void assertLoopThreeFadesFromWrapClockWhenStreamingPositionStaysSmall(
            boolean combat, long durationMillis, long seed) {
        DirectorHarness harness = combatHarness(seed);
        String firstId = combat ? "combat-stream-a" : "boss-stream-a";
        String secondId = combat ? "combat-stream-b" : "boss-stream-b";
        if (durationMillis == 0L) {
            firstId = firstId + "-nodur";
            secondId = secondId + "-nodur";
        }
        long loopPeriod = 59_000L;
        long streamingPosition = 1_500L;
        LibraryTrack first = trackWithDuration(firstId, durationMillis);
        LibraryTrack second = FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, secondId);
        harness.library.pinTrackWithAlternate(first, second);
        if (combat) {
            enterCombat(harness);
        } else {
            enterBoss(harness);
        }
        harness.completeEntryDelay();
        assertEquals(durationMillis, first.durationMillis());
        assertEquals(firstId, harness.audio.currentTrackId);

        String captured;
        int loopThreeLogs;
        try (LogCapture logs = LogCapture.attach(PlaybackLifecycleLog.class)) {
            playStreamingBufferLoop(harness, loopPeriod, streamingPosition, combat);
            playStreamingBufferLoop(harness, loopPeriod, streamingPosition, combat);
            captured = logs.joined();
            loopThreeLogs = countLog(logs, "Playback loop 3");
        }
        assertEquals(2, harness.audio.completedLoops);
        assertFalse(harness.director.looping());
        assertEquals(firstId, harness.audio.currentTrackId);
        assertTrue(harness.audio.positionMillis <= 2_000L,
                "streaming playback position must stay inside the queued buffer window");
        assertTrue(harness.audio.fades.isEmpty(),
                "fade must not start on the completed=2 wrap tick when position is a small buffer window");

        holdLaneKeepingStreamingPosition(harness, combat, streamingPosition, 1_000L);
        assertTrue(harness.audio.fades.isEmpty(),
                "fade must not start at the beginning of loop 3 when position stays small");
        assertEquals(firstId, harness.audio.currentTrackId);

        holdLaneKeepingStreamingPosition(
                harness,
                combat,
                streamingPosition,
                loopPeriod - DirectorSettings.DEFAULT_FADE_OUT_MILLIS - 2_000L);
        assertTrue(harness.audio.fades.isEmpty(),
                "fade must wait until wrap-clock loop 3 reaches the last fade window");
        assertEquals(firstId, harness.audio.currentTrackId);

        holdLaneKeepingStreamingPosition(harness, combat, streamingPosition, 1_000L);
        assertEquals(1, harness.audio.fades.size());
        assertTrue(harness.audio.lastFadeWhilePlaying,
                "loop 3 must still be playing when the rotation fade starts");
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, harness.audio.fades.get(0).fadeMillis());

        holdLane(harness, combat, DirectorSettings.DEFAULT_FADE_OUT_MILLIS);
        int playsAfterFade = harness.audio.plays.size();
        long breather = combat
                ? MusicDirector.COMBAT_LOOP_BREATHER_MILLIS
                : MusicDirector.BOSS_LOOP_BREATHER_MILLIS;
        holdLane(harness, combat, breather - 1_000L);
        assertEquals(playsAfterFade, harness.audio.plays.size());
        holdLane(harness, combat, 2_000L);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(secondId, harness.audio.currentTrackId);
        assertEquals(1, loopThreeLogs, captured);
        assertTrue(captured.contains("INFO:Playback loop 3 track=" + firstId
                + " loop_length_ms=" + loopPeriod
                + " fade_out_ms=" + DirectorSettings.DEFAULT_FADE_OUT_MILLIS), captured);
    }

    private static void playStreamingBufferLoop(
            DirectorHarness harness, long loopPeriodMillis, long streamingPosition, boolean combat) {
        holdLaneKeepingStreamingPosition(harness, combat, streamingPosition, loopPeriodMillis);
        harness.audio.wrapOnce();
        harness.audio.setAbsolutePositionMillis(streamingPosition);
        if (combat) {
            harness.observe(combatSnapshot(harness));
        } else {
            harness.observe(bossSnapshot());
        }
    }

    private static void holdLaneKeepingStreamingPosition(
            DirectorHarness harness, boolean combat, long streamingPosition, long durationMillis) {
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            harness.audio.setAbsolutePositionMillis(streamingPosition);
            holdLane(harness, combat, step);
            remaining -= step;
        }
    }

    private static LibraryTrack trackWithDuration(String id, long durationMillis) {
        return new LibraryTrack(
                id,
                Path.of("fake", id + ".ogg"),
                durationMillis,
                TrackLengthBucket.MEDIUM,
                null,
                false,
                true);
    }

    private static void playUnknownDurationLoop(
            DirectorHarness harness, long loopPeriodMillis, boolean combat) {
        harness.audio.setAbsolutePositionMillis(0L);
        holdLaneAdvancingAbsolutePosition(harness, combat, loopPeriodMillis);
        observeWrap(harness, combat);
        harness.audio.setAbsolutePositionMillis(loopPeriodMillis);
    }

    private static void playLoopLeavingCumulativeEnd(
            DirectorHarness harness, long loopPeriodMillis, boolean combat) {
        // While looping, production snapshots stay inside the current loop.
        harness.audio.setAbsolutePositionMillis(0L);
        holdLaneAdvancingAbsolutePosition(harness, combat, loopPeriodMillis);
        observeWrap(harness, combat);
        // Production framesPlayed does not reset; the wrap tick can still sit
        // at the previous loop end until a later cumulative snapshot.
        harness.audio.setAbsolutePositionMillis(loopPeriodMillis);
    }

    private static void wrapAndHoldCombat(DirectorHarness harness) {
        holdCombat(harness, FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "clock").durationMillis());
        observeWrap(harness, true);
    }

    private static void playShortenedLoop(DirectorHarness harness, long loopPeriodMillis) {
        long remaining = loopPeriodMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            harness.audio.advancePositionMillis(step);
            holdCombat(harness, step);
            remaining -= step;
        }
        observeWrap(harness, true);
        harness.audio.setAbsolutePositionMillis(0L);
    }

    private static void wrapAndHoldBoss(DirectorHarness harness) {
        holdBoss(harness, FakeTrackLibrary.trackFor(TrackLengthBucket.MEDIUM, "clock").durationMillis());
        observeWrap(harness, false);
    }

    private static void observeWrap(DirectorHarness harness, boolean combat) {
        harness.audio.wrapOnce();
        if (combat) {
            harness.observe(combatSnapshot(harness));
        } else {
            harness.observe(bossSnapshot());
        }
    }

    private static void finishLoop(DirectorHarness harness, boolean combat) {
        harness.audio.finishCurrent();
        if (combat) {
            harness.observe(combatSnapshot(harness));
        } else {
            harness.observe(bossSnapshot());
        }
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
    }

    private static void enterCombat(DirectorHarness harness) {
        harness.observe(combatSnapshot(harness));
    }

    private static void enterBoss(DirectorHarness harness) {
        ContextSnapshot boss = bossSnapshot();
        harness.observe(boss);
        harness.hold(boss, ContextStabilizer.BOSS_HOLD_MILLIS);
    }

    private static void holdCombat(DirectorHarness harness, long durationMillis) {
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            harness.hold(combatSnapshot(harness), step);
            remaining -= step;
        }
    }

    private static void holdCombatAdvancingAbsolutePosition(DirectorHarness harness, long durationMillis) {
        holdLaneAdvancingAbsolutePosition(harness, true, durationMillis);
    }

    private static void holdLane(DirectorHarness harness, boolean combat, long durationMillis) {
        if (combat) {
            holdCombat(harness, durationMillis);
        } else {
            holdBoss(harness, durationMillis);
        }
    }

    private static void holdLaneAdvancingAbsolutePosition(
            DirectorHarness harness, boolean combat, long durationMillis) {
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            harness.audio.advancePositionMillis(step);
            if (combat) {
                harness.hold(combatSnapshot(harness), step);
            } else {
                harness.hold(bossSnapshot(), step);
            }
            remaining -= step;
        }
    }

    private static void holdBoss(DirectorHarness harness, long durationMillis) {
        harness.hold(bossSnapshot(), durationMillis);
    }

    private static ContextSnapshot combatSnapshot(DirectorHarness harness) {
        return Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build();
    }

    private static ContextSnapshot bossSnapshot() {
        return Snapshots.builder().bossBarVisible(true).build();
    }

    private static PlaybackPriority lastPriority(DirectorHarness harness) {
        return harness.library.requests.get(harness.library.requests.size() - 1).priority();
    }

    private static int countLog(LogCapture logs, String needle) {
        int count = 0;
        for (String line : logs.messages()) {
            if (line.contains(needle)) {
                count++;
            }
        }
        return count;
    }
}
