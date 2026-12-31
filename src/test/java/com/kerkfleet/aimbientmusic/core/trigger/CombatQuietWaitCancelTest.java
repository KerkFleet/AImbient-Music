package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;

/**
 * Fake-clock tests for quiet-wait and min-play hold cancel rules.
 */
class CombatQuietWaitCancelTest {

    private static final long SEED = 53L;
    private static final long WAIT_PROBE_MILLIS = 4_000L;
    private static final long HOLD_CANCEL_AT_MILLIS = 10_000L;

    @ParameterizedTest(name = "{0}")
    @MethodSource("cancelEvents")
    @DisplayName("Cancel events at 4 s keep combat and the same track")
    void cancelEventsAtFourSecondsKeepSameTrack(String name, CancelEvent event) {
        DirectorHarness harness = playingCombat();
        String track = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();
        int generations = harness.generation.requests.size();

        enterQuietWait(harness);
        harness.hold(Snapshots.plains(), WAIT_PROBE_MILLIS);
        assertCombatStillPlaying(harness, track);

        harness.observe(event.snapshot(harness));
        assertCombatStillPlaying(harness, track);
        assertEquals(plays, harness.audio.plays.size());
        assertTrue(harness.audio.fades.isEmpty());
        assertEquals(generations, harness.generation.requests.size());
        assertFalse(startedNewCombatTrack(harness, plays));

        harness.hold(Snapshots.plains(), 4_900L);
        assertCombatStillPlaying(harness, track);
        harness.hold(Snapshots.plains(), 100L);
        assertCombatEndedOrHeld(harness);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nonCancelEvents")
    @DisplayName("Non-cancel events at 4 s leave the original quiet wait unchanged")
    void nonCancelEventsAtFourSecondsLeaveWaitUnchanged(String name, CancelEvent event) {
        DirectorHarness harness = playingCombat();
        String track = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();
        int generations = harness.generation.requests.size();

        enterQuietWait(harness);
        harness.hold(Snapshots.plains(), WAIT_PROBE_MILLIS);
        assertCombatStillPlaying(harness, track);

        harness.observe(event.snapshot(harness));
        assertCombatStillPlaying(harness, track);
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(generations, harness.generation.requests.size());

        harness.hold(event.snapshot(harness), 900L);
        assertCombatStillPlaying(harness, track);
        harness.hold(event.snapshot(harness), 100L);
        assertCombatEndedOrHeld(harness);
    }

    @Test
    @DisplayName("After cancel, combat stays active at 4.9 s of a new quiet wait and ends at 5 s")
    void cancelStartsANewFullFiveSecondWait() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        harness.observe(Snapshots.plains());
        harness.observe(countingAggro());
        assertTrue(harness.stabilizer.inCombat());

        harness.hold(Snapshots.plains(), WAIT_PROBE_MILLIS);
        assertTrue(harness.stabilizer.inCombat());

        harness.observe(countingAggro());
        assertTrue(harness.stabilizer.inCombat());

        harness.hold(Snapshots.plains(), 4_900L);
        assertTrue(harness.stabilizer.inCombat());
        harness.hold(Snapshots.plains(), 100L);
        assertFalse(harness.stabilizer.inCombat());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.COMBAT_END));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cancelEvents")
    @DisplayName("Min-play hold cancel keeps the same looping track past 15, 20, and 25 s")
    void minPlayHoldCancelKeepsSameLoopingTrack(String name, CancelEvent event) {
        DirectorHarness harness = playingCombat();
        String track = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();
        int generations = harness.generation.requests.size();

        enterMinPlayHold(harness);
        assertEquals(HOLD_CANCEL_AT_MILLIS, harness.director.combatPlayElapsedMillis());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.fades.isEmpty());

        harness.observe(event.snapshot(harness));
        assertEquals(MusicDirectorState.PLAYING, harness.director.state(), name);
        assertEquals(track, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertTrue(harness.director.looping());
        assertTrue(harness.audio.looping);
        assertTrue(harness.audio.fades.isEmpty());
        assertEquals(generations, harness.generation.requests.size());
        assertFalse(startedNewCombatTrack(harness, plays));

        holdUntilCombatPlay(harness, countingAggro(), 15_000L);
        assertEquals(track, harness.audio.currentTrackId);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.director.looping());
        assertTrue(harness.audio.fades.isEmpty());

        holdUntilCombatPlay(harness, countingAggro(), 20_000L);
        assertEquals(track, harness.audio.currentTrackId);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.fades.isEmpty());

        holdUntilCombatPlay(harness, countingAggro(), 25_000L);
        assertEquals(track, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(generations, harness.generation.requests.size());
        assertTrue(harness.audio.fades.isEmpty());
        assertEquals(0, harness.generation.requests.size());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nonCancelEvents")
    @DisplayName("Non-cancel events during the hold leave the fade start at 15 s")
    void nonCancelEventsLeaveHoldAndFadeAtFifteenSeconds(String name, CancelEvent event) {
        DirectorHarness harness = playingCombat();
        enterMinPlayHold(harness);

        harness.observe(event.snapshot(harness));
        assertEquals(MusicDirectorState.PLAYING, harness.director.state(), name);
        assertFalse(harness.director.looping(), name);
        assertTrue(harness.audio.fades.isEmpty());

        holdUntilCombatPlay(harness, event.snapshot(harness), 14_900L);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.fades.isEmpty());

        harness.hold(event.snapshot(harness), 100L);
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertEquals(1, harness.audio.fades.size());
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, harness.audio.fades.get(0).fadeMillis());
    }

    @Test
    @DisplayName("Regression: fall damage during the quiet wait does not keep combat alive")
    void fallDamageDuringQuietWaitDoesNotKeepCombatAlive() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        harness.observe(Snapshots.plains());
        harness.observe(countingAggro());
        assertTrue(harness.stabilizer.inCombat());

        harness.hold(Snapshots.plains(), WAIT_PROBE_MILLIS);
        ContextSnapshot fall = Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .noHostile()
                .build();
        harness.observe(fall);
        harness.hold(fall, 900L);
        assertTrue(harness.stabilizer.inCombat());
        harness.hold(fall, 100L);
        assertFalse(harness.stabilizer.inCombat());
    }

    @Test
    @DisplayName("Combat damage after the hold ends does not start combat without counting aggro")
    void combatDamageAfterHoldEndsDoesNotStartCombat() {
        DirectorHarness harness = playingCombat();
        harness.hold(countingAggro(), 16_000L);
        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertFalse(harness.audio.fades.isEmpty());

        int plays = harness.audio.plays.size();
        int generations = harness.generation.requests.size();
        ContextSnapshot hitWithoutAggro = Snapshots.builder()
                .nearbyHostilesWithoutAggro(1, 8.0)
                .lastDamageDealtMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
        harness.observe(hitWithoutAggro);
        harness.hold(hitWithoutAggro, 3_000L);

        assertEquals(PlaybackPriority.AMBIENT, harness.director.currentPriority());
        assertEquals(generations, harness.generation.requests.size());
        assertFalse(harness.director.looping());
        assertTrue(harness.audio.plays.size() >= plays);
    }

    @Test
    @DisplayName("Regression: combat resume during the min-play hold keeps the current track")
    void holdResumeKeepsCurrentTrackWithoutCrossfade() {
        DirectorHarness harness = playingCombat();
        String track = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();
        int generations = harness.generation.requests.size();

        enterMinPlayHold(harness);
        harness.observe(countingAggro());

        assertEquals(track, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertTrue(harness.audio.fades.isEmpty());
        assertTrue(harness.director.looping());
        assertEquals(generations, harness.generation.requests.size());
        assertFalse(startedNewCombatTrack(harness, plays));
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
    }

    private static void assertCombatStillPlaying(DirectorHarness harness, String track) {
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertEquals(track, harness.audio.currentTrackId);
        assertTrue(harness.director.looping());
    }

    private static void assertCombatEndedOrHeld(DirectorHarness harness) {
        assertFalse(harness.director.looping());
        assertTrue(harness.director.state() == MusicDirectorState.PLAYING
                || harness.director.state() == MusicDirectorState.COOLDOWN);
    }

    private static boolean startedNewCombatTrack(DirectorHarness harness, int playsBefore) {
        return harness.audio.plays.size() > playsBefore;
    }

    private static Stream<Arguments> cancelEvents() {
        return Stream.of(
                Arguments.of("aggro line of sight", (CancelEvent) CombatQuietWaitCancelTest::aggroLos),
                Arguments.of("aggro recent hit", (CancelEvent) CombatQuietWaitCancelTest::aggroRecentHit),
                Arguments.of("aggro mob hits player", (CancelEvent) CombatQuietWaitCancelTest::aggroHitPlayer),
                Arguments.of("player hits hostile", (CancelEvent) CombatQuietWaitCancelTest::playerHitsHostile),
                Arguments.of("player hits aggro mob", (CancelEvent) CombatQuietWaitCancelTest::playerHitsAggro),
                Arguments.of(
                        "player hits provoked neutral",
                        (CancelEvent) CombatQuietWaitCancelTest::playerHitsProvokedNeutral),
                Arguments.of(
                        "fallback mob hits player",
                        (CancelEvent) CombatQuietWaitCancelTest::fallbackHitsPlayer),
                Arguments.of(
                        "player hits fallback mob",
                        (CancelEvent) CombatQuietWaitCancelTest::playerHitsFallback));
    }

    private static Stream<Arguments> nonCancelEvents() {
        return Stream.of(
                Arguments.of("walled aggro mob", (CancelEvent) CombatQuietWaitCancelTest::walledAggro),
                Arguments.of("nearby non-aggro mob", (CancelEvent) CombatQuietWaitCancelTest::nonAggroMob),
                Arguments.of("player hits cow", (CancelEvent) CombatQuietWaitCancelTest::playerHitsCow),
                Arguments.of(
                        "player hits unprovoked enderman",
                        (CancelEvent) CombatQuietWaitCancelTest::playerHitsUnprovokedEnderman),
                Arguments.of(
                        "player hits unprovoked piglin",
                        (CancelEvent) CombatQuietWaitCancelTest::playerHitsUnprovokedPiglin),
                Arguments.of(
                        "player hits unprovoked wolf",
                        (CancelEvent) CombatQuietWaitCancelTest::playerHitsUnprovokedWolf),
                Arguments.of("fall damage", (CancelEvent) CombatQuietWaitCancelTest::fallDamage),
                Arguments.of("lava damage", (CancelEvent) CombatQuietWaitCancelTest::lavaDamage),
                Arguments.of("fire damage", (CancelEvent) CombatQuietWaitCancelTest::fireDamage),
                Arguments.of("drowning damage", (CancelEvent) CombatQuietWaitCancelTest::drowningDamage),
                Arguments.of(
                        "cow hit with fallback damage fields",
                        (CancelEvent) CombatQuietWaitCancelTest::cowHitFallbackFields));
    }

    private static ContextSnapshot countingAggro() {
        return Snapshots.builder().countingAggroMobs(1).hostileNearby().build();
    }

    private static ContextSnapshot combatMusic() {
        return Snapshots.builder().combatMusic().hostileNearby().build();
    }

    private static ContextSnapshot aggroLos(DirectorHarness harness) {
        return Snapshots.builder().countingAggroMobs(1).hostileNearby().build();
    }

    private static ContextSnapshot aggroRecentHit(DirectorHarness harness) {
        return Snapshots.builder()
                .countingAggroMobs(1)
                .nearbyHostilesWithoutAggro(1, 8.0)
                .countingAggroMobs(1)
                .lastDamageTakenMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot aggroHitPlayer(DirectorHarness harness) {
        return Snapshots.builder()
                .countingAggroMobs(1)
                .hostileNearby()
                .lastDamageTakenMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot playerHitsHostile(DirectorHarness harness) {
        return Snapshots.builder()
                .nearbyHostilesWithoutAggro(1, 8.0)
                .lastDamageDealtMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot playerHitsAggro(DirectorHarness harness) {
        return Snapshots.builder()
                .countingAggroMobs(1)
                .hostileNearby()
                .lastDamageDealtMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot playerHitsProvokedNeutral(DirectorHarness harness) {
        return Snapshots.builder()
                .lastDamageDealtMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot fallbackHitsPlayer(DirectorHarness harness) {
        return Snapshots.builder()
                .countingAggroMobs(1)
                .hostileNearby()
                .lastDamageTakenMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot playerHitsFallback(DirectorHarness harness) {
        return Snapshots.builder()
                .countingAggroMobs(1)
                .hostileNearby()
                .lastDamageDealtMillis(harness.clock.millis())
                .combatDamage(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot walledAggro(DirectorHarness harness) {
        return Snapshots.builder().nearbyHostilesWithoutAggro(1, 8.0).build();
    }

    private static ContextSnapshot nonAggroMob(DirectorHarness harness) {
        return Snapshots.builder().nearbyHostilesWithoutAggro(1, 5.0).build();
    }

    private static ContextSnapshot playerHitsCow(DirectorHarness harness) {
        return Snapshots.builder()
                .noHostile()
                .lastDamageDealtMillis(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot playerHitsUnprovokedEnderman(DirectorHarness harness) {
        return Snapshots.builder()
                .nearbyHostilesWithoutAggro(1, 6.0)
                .lastDamageDealtMillis(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot playerHitsUnprovokedPiglin(DirectorHarness harness) {
        return Snapshots.builder()
                .nearbyHostilesWithoutAggro(1, 6.0)
                .lastDamageDealtMillis(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot playerHitsUnprovokedWolf(DirectorHarness harness) {
        return Snapshots.builder()
                .noHostile()
                .lastDamageDealtMillis(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot fallDamage(DirectorHarness harness) {
        return Snapshots.builder()
                .noHostile()
                .lastDamageTakenMillis(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot lavaDamage(DirectorHarness harness) {
        return Snapshots.builder()
                .noHostile()
                .lastDamageTakenMillis(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot fireDamage(DirectorHarness harness) {
        return Snapshots.builder()
                .noHostile()
                .lastDamageTakenMillis(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot drowningDamage(DirectorHarness harness) {
        return Snapshots.builder()
                .noHostile()
                .activity("swimming")
                .lastDamageTakenMillis(harness.clock.millis())
                .build();
    }

    private static ContextSnapshot cowHitFallbackFields(DirectorHarness harness) {
        return Snapshots.builder()
                .noHostile()
                .lastDamageDealtMillis(harness.clock.millis())
                .lastDamageTakenMillis(harness.clock.millis())
                .build();
    }

    private static DirectorHarness playingCombat() {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS));
        harness.finishWarmup();
        harness.completeEntryDelay();
        harness.observe(combatMusic());
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(PlaybackPriority.COMBAT, harness.director.currentPriority());
        assertTrue(harness.director.looping());
        return harness;
    }

    private static void enterQuietWait(DirectorHarness harness) {
        harness.hold(countingAggro(), 1_000L);
        harness.observe(Snapshots.plains());
    }

    private static void enterMinPlayHold(DirectorHarness harness) {
        harness.hold(countingAggro(), 5_000L);
        harness.hold(Snapshots.plains(), ContextStabilizer.COMBAT_EXIT_QUIET_MILLIS);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.fades.isEmpty());
        assertFalse(harness.director.looping());
    }

    private static void holdUntilCombatPlay(
            DirectorHarness harness, ContextSnapshot snapshot, long targetMillis) {
        long remaining = targetMillis - harness.director.combatPlayElapsedMillis();
        if (remaining > 0L) {
            harness.hold(snapshot, remaining);
        }
    }

    @FunctionalInterface
    private interface CancelEvent {
        ContextSnapshot snapshot(DirectorHarness harness);
    }
}
