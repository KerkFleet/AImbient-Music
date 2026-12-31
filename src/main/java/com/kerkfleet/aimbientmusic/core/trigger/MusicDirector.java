package com.kerkfleet.aimbientmusic.core.trigger;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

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
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;
import com.kerkfleet.aimbientmusic.generation.GenerationBudgetGate;

/**
 * Four-state pacing director. It is the only caller of the library, audio, and
 * generation ports. Every tick evaluates settled context, including while a
 * track is playing, so combat and boss can preempt. A settled dimension or
 * environment change fades ambient playback out over the configured fade-out
 * duration, then uses the normal cooldown. Environment cuts also wait for a
 * 50 s ambient play floor. Combat and boss playback are left alone.
 * When a Generation Frequency roll passes and generation is eligible, a saved
 * match waits in {@code LOADING_OR_GENERATING} for the new track. Ambient and
 * boss wait up to {@link #AMBIENT_BOSS_GENERATION_WAIT_MILLIS}; combat waits up
 * to the configured combat generation wait (default
 * {@link #COMBAT_GENERATION_WAIT_MILLIS}), then falls back to the saved match
 * and lets background generation finish. Soft triggers during that wait keep
 * waiting instead of playing the saved match. A no-match load still waits
 * through the existing HTTP or poll timeout while that request stays in flight.
 *
 * Listener callbacks are queued and applied on the next {@link #onTick}.
 * Clock and {@link Random} are injected. This class never opens a network
 * connection.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class MusicDirector implements PlaybackListener {

    static final long LOADING_TIMEOUT_MILLIS = 30_000L;
    static final long AMBIENT_BOSS_GENERATION_WAIT_MILLIS = 20_000L;
    static final long COMBAT_GENERATION_WAIT_MILLIS = 8_000L;
    static final long NO_MATCH_RETRY_MILLIS = 30_000L;
    static final long AMBIENT_FADE_MIN_MILLIS = 2_000L;
    static final long AMBIENT_FADE_MAX_MILLIS = 6_000L;
    static final long AMBIENT_DELAY_MIN_MILLIS = 0L;
    static final long AMBIENT_DELAY_MAX_MILLIS = 2_000L;
    static final long HARD_FADE_MIN_MILLIS = 500L;
    static final long HARD_FADE_MAX_MILLIS = 1_000L;
    static final long COMBAT_INTERRUPT_FADE_MIN_MILLIS = 1_500L;
    static final long COMBAT_INTERRUPT_FADE_MAX_MILLIS = 2_000L;
    static final long BOSS_INTERRUPT_FADE_MIN_MILLIS = 1_000L;
    static final long BOSS_INTERRUPT_FADE_MAX_MILLIS = 1_500L;
    static final long AMBIENT_MIN_PLAY_MILLIS = 50_000L;
    static final long DEATH_FADE_MILLIS = 1_000L;
    static final long PLAYER_TOGGLE_FADE_MILLIS = 2_000L;
    static final long FLAG_SKIP_FADE_MILLIS = 1_500L;
    static final long FLAG_SKIP_GUARD_MILLIS = 2_000L;
    static final long COMBAT_LOOP_BREATHER_MILLIS = 4_000L;
    static final long BOSS_LOOP_BREATHER_MILLIS = 2_500L;

    private static final Logger LOGGER = LogManager.getLogger(MusicDirector.class);

    private final Clock clock;
    private final Random random;
    private final TrackLibraryPort library;
    private final AudioPlaybackPort audio;
    private final GenerationPort generation;
    private final ContextStabilizer stabilizer;
    private final PacingPolicy pacingPolicy;
    private final TrackLengthPolicy trackLengthPolicy;
    private final PauseAwareTimer warmupTimer;
    private final PauseAwareTimer cooldownTimer;
    private final PauseAwareTimer loadingTimer;
    private final PauseAwareTimer entryDelayTimer;
    private final PauseAwareTimer idleTimer;
    private final PauseAwareTimer noMatchRetryTimer;
    private final PauseAwareTimer ambientFadeTimer;
    private final PauseAwareTimer ambientPlayTimer;
    private final PauseAwareTimer combatPlayTimer;
    private final PauseAwareTimer combatReentryTimer;
    private final PauseAwareTimer marathonStretchTimer;
    private final PauseAwareTimer marathonBreatherTimer;
    private final PauseAwareTimer loopBreatherTimer;
    private final PauseAwareTimer lastLoopPlayTimer;
    private final PauseAwareTimer loopPeriodTimer;
    private final PauseAwareTimer loopRotationFadeTimer;
    private final PauseAwareTimer flagSkipFadeTimer;
    private final ConcurrentLinkedQueue<QueuedPlaybackEvent> playbackEvents = new ConcurrentLinkedQueue<>();

    private DirectorSettings settings;
    private DirectorSettings pendingSettings;
    private MusicDirectorState state = MusicDirectorState.IDLE;
    private String sessionId;
    private ContextSnapshot settled;
    private ContextSnapshot previousSettled;
    private boolean paused;
    private boolean ducked;
    private boolean dead;
    private boolean looping;
    private boolean combatOrBossActive;
    private boolean failedAlternateAttempted;
    private boolean ambientArmed;
    private boolean warmupAmbientArmed;
    private boolean dawnActive;
    private boolean duskActive;
    private boolean thunderstormActive;
    private boolean skippedAmbientThisTick;
    private boolean ambientFadeHold;
    private boolean deferredUndergroundFade;
    private String ambientPlayEnvironment;
    private long cooldownDurationMillis;
    private long entryDelayDurationMillis;
    private long settledIdleMillis;
    private long lastSettledChangeElapsed;
    private LibraryTrack currentTrack;
    private TrackRequest pendingRequest;
    private PlaybackPriority currentPriority = PlaybackPriority.AMBIENT;
    private String generationRequestId;
    private PendingStart pendingStart;
    private boolean waitingForGeneratedTrack;
    private LibraryTrack fallbackTrack;
    private boolean waitHard;
    private TransitionMode waitMode;
    private boolean deferredCombatEndFade;
    private boolean finishLoopForRotation;
    private boolean finishLoopForMarathon;
    private boolean loopRotationFadeActive;
    private boolean loopBreatherActive;
    private boolean marathonBreatherActive;
    private boolean combatReentryActive;
    private boolean marathonStretchActive;
    private boolean combatPlayActive;
    private int completedPlays;
    private int observedWraps;
    private long observedLoopMillis;
    private boolean loopThreeTimingLogged;
    private long loopBreatherDurationMillis;
    private String lastLaneTrackId;
    private LibraryTrack lastLaneTrack;
    private PlaybackPriority rotationLane;
    private String nextTrackSource = PlaybackLifecycleLog.SOURCE_SAVED;
    private boolean playerEnabled = true;
    private boolean flagSkipFadeActive;
    private boolean flagSkipAwaitingNext;
    private long flagSkipNextStartedMillis = -1L;
    private boolean allFlaggedToastPending;
    private String allFlaggedToastContext;

    /**
     * Creates a director with injected collaborators.
     *
     * @param clock      monotonic clock
     * @param random     source for rolls, gaps, fades, and vignettes
     * @param library    local track library
     * @param audio      playback port
     * @param generation generation port; Phase 1a uses {@code NoGeneration}
     * @param settings   player and pacing settings
     */
    public MusicDirector(
            Clock clock,
            Random random,
            TrackLibraryPort library,
            AudioPlaybackPort audio,
            GenerationPort generation,
            DirectorSettings settings) {
        this(clock, random, library, audio, generation, settings, CombatIntensity.DEFAULT);
    }

    /**
     * Creates a director with an explicit combat-music intensity.
     *
     * @param clock      monotonic clock
     * @param random     source for rolls, gaps, fades, and vignettes
     * @param library    local track library
     * @param audio      playback port
     * @param generation generation port
     * @param settings   player and pacing settings
     * @param intensity  threat table; {@code null} uses the default
     */
    public MusicDirector(
            Clock clock,
            Random random,
            TrackLibraryPort library,
            AudioPlaybackPort audio,
            GenerationPort generation,
            DirectorSettings settings,
            CombatIntensity intensity) {
        this.clock = Objects.requireNonNull(clock, "clock cannot be null");
        this.random = Objects.requireNonNull(random, "random cannot be null");
        this.library = Objects.requireNonNull(library, "library cannot be null");
        this.audio = Objects.requireNonNull(audio, "audio cannot be null");
        this.generation = Objects.requireNonNull(generation, "generation cannot be null");
        this.settings = Objects.requireNonNull(settings, "settings cannot be null");
        this.stabilizer = new ContextStabilizer(clock, random, intensity);
        this.pacingPolicy = new PacingPolicy(random);
        this.trackLengthPolicy = new TrackLengthPolicy(random);
        this.warmupTimer = new PauseAwareTimer(clock);
        this.cooldownTimer = new PauseAwareTimer(clock);
        this.loadingTimer = new PauseAwareTimer(clock);
        this.entryDelayTimer = new PauseAwareTimer(clock);
        this.idleTimer = new PauseAwareTimer(clock);
        this.noMatchRetryTimer = new PauseAwareTimer(clock);
        this.ambientFadeTimer = new PauseAwareTimer(clock);
        this.ambientPlayTimer = new PauseAwareTimer(clock);
        this.combatPlayTimer = new PauseAwareTimer(clock);
        this.combatReentryTimer = new PauseAwareTimer(clock);
        this.marathonStretchTimer = new PauseAwareTimer(clock);
        this.marathonBreatherTimer = new PauseAwareTimer(clock);
        this.loopBreatherTimer = new PauseAwareTimer(clock);
        this.lastLoopPlayTimer = new PauseAwareTimer(clock);
        this.loopPeriodTimer = new PauseAwareTimer(clock);
        this.loopRotationFadeTimer = new PauseAwareTimer(clock);
        this.flagSkipFadeTimer = new PauseAwareTimer(clock);
        this.audio.setListener(this);
    }

    /**
     * Evaluates one 1 Hz snapshot. Applies queued playback callbacks first.
     *
     * @param snapshot current observation
     */
    public void onTick(ContextSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot cannot be null");
        skippedAmbientThisTick = false;
        boolean pausedNow = snapshot.paused();
        paused = pausedNow;
        applyPauseAudio(pausedNow);

        stabilizer.setCombatHoldActive(deferredCombatEndFade);
        StabilizerTick tick = stabilizer.tick(snapshot);
        boolean newSession = sessionId == null || !snapshot.sessionId().equals(sessionId);
        if (newSession) {
            applyQueuedCallbacks();
            beginSession(snapshot, tick);
            syncPauseAudio(pausedNow);
        }

        settled = tick.settled();
        combatOrBossActive = tick.combatMusicReady() || tick.nearBoss();
        if (!newSession) {
            applyQueuedCallbacks();
        }
        tickTimers(pausedNow);
        maybeFinishFlagSkipFade();
        noteCompletedLoopWraps();
        maybeStopLoopingAtCap();
        maybeFadeLastLoopForRotation();
        maybeFinishLoopForMarathon();
        maybeCompleteDeferredCombatFade();
        maybeCompleteLoopRotationFade();
        maybeCompleteLoopBreather();
        maybeCompleteMarathonBreather();
        updateIdleClock(tick);

        if (isDead(snapshot)) {
            handleDeath();
            previousSettled = settled;
            return;
        }
        dead = false;

        if (!warmupComplete()) {
            previousSettled = settled;
            return;
        }
        if (!warmupAmbientArmed) {
            warmupAmbientArmed = true;
            ambientArmed = true;
        }

        if (playerEnabled && state == MusicDirectorState.LOADING_OR_GENERATING && !hasHardStart(tick)) {
            handleLoadingTick();
        }
        maybeRetuneCooldownForFrequency();
        if (state == MusicDirectorState.COOLDOWN && cooldownTimer.hasReached(cooldownDurationMillis)) {
            enterIdle();
        }

        if (playerEnabled && !flagSkipFadeActive) {
            evaluateTriggers(tick);
            maybeCompleteDeferredUndergroundFade(snapshot);
            recoverActiveCombatPlayback(tick);
            maybeAmbientNudge();
            maybeAmbientIdleStart();
            maybeNoMatchRetry();
        }
        previousSettled = settled;
    }

    /**
     * Turns playback, selection, and new generation on or off. Context tracking
     * continues while off. Turning off fades the current track over 2 s.
     * Turning on does not replay the faded track.
     *
     * @param enabled true to allow the normal director path
     */
    public void applyPlayerEnabled(boolean enabled) {
        if (playerEnabled == enabled) {
            return;
        }
        playerEnabled = enabled;
        if (enabled) {
            if (warmupComplete()) {
                ambientArmed = true;
            }
            return;
        }
        pendingStart = null;
        looping = false;
        audio.setLooping(false);
        fadeOutAndStop(PLAYER_TOGGLE_FADE_MILLIS, FadeReason.SOFT_INTERRUPT, "player_toggle_off");
        currentTrack = null;
        if (state == MusicDirectorState.PLAYING || state == MusicDirectorState.COOLDOWN) {
            state = MusicDirectorState.IDLE;
        }
        ambientArmed = false;
    }

    /**
     * Whether the player toggle currently allows playback.
     *
     * @return true when AImbient Music is on
     */
    public boolean playerEnabled() {
        return playerEnabled;
    }

    /**
     * True while a flag-skip fade is running, while the next track is still
     * being chosen, or during the first 2.0 s after that next track starts.
     * Ignored presses do not extend the window.
     *
     * @return whether further F7 presses must wait
     */
    public boolean flagSkipGuardActive() {
        if (flagSkipFadeActive || flagSkipAwaitingNext) {
            return true;
        }
        if (flagSkipNextStartedMillis < 0L) {
            return false;
        }
        return clock.millis() - flagSkipNextStartedMillis < FLAG_SKIP_GUARD_MILLIS;
    }

    /**
     * Current playback id from the audio snapshot. During a crossfade this is
     * the incoming track once it has started.
     *
     * @return track id, or null when nothing is playing
     */
    public String snapshotTrackId() {
        return audio.snapshot().trackId();
    }

    /**
     * Whether the snapshot reports a playing AImbient track.
     *
     * @return true when a track id is present and playback is active
     */
    public boolean snapshotPlaying() {
        var snapshot = audio.snapshot();
        return snapshot.playing() && snapshot.trackId() != null && !snapshot.trackId().isBlank();
    }

    /**
     * Fades the current track over 1.5 s and queues the next normal selection
     * for the current context. Minimum play floors and loop caps are ignored.
     *
     * @return true when a playing track was skipped
     */
    public boolean skipPlayingTrack() {
        if (!playerEnabled || !snapshotPlaying()) {
            return false;
        }
        pendingStart = null;
        looping = false;
        audio.setLooping(false);
        fadeOutAndStop(FLAG_SKIP_FADE_MILLIS, FadeReason.SOFT_INTERRUPT, "flag_skip");
        currentTrack = null;
        combatPlayActive = false;
        deferredCombatEndFade = false;
        finishLoopForRotation = false;
        finishLoopForMarathon = false;
        flagSkipFadeActive = true;
        flagSkipAwaitingNext = true;
        flagSkipNextStartedMillis = -1L;
        flagSkipFadeTimer.reset();
        state = MusicDirectorState.IDLE;
        ambientArmed = false;
        return true;
    }

    /**
     * Takes a pending all-flagged actionbar notice. Shown once per context.
     *
     * @return true when the toast should be posted
     */
    public boolean consumeAllFlaggedToast() {
        if (!allFlaggedToastPending) {
            return false;
        }
        allFlaggedToastPending = false;
        return true;
    }

    /**
     * Queues settings. Track length and generation settings apply at the next
     * transition. A Music Frequency change during cooldown applies on the next
     * tick and redraws the silence gap.
     *
     * @param next new settings
     */
    public void updateSettings(DirectorSettings next) {
        Objects.requireNonNull(next, "settings cannot be null");
        pendingSettings = next;
    }

    /**
     * Applies Combat Intensity at the next combat decision. Current combat
     * music is not cut.
     *
     * @param intensity threat table; {@code null} uses the default
     */
    public void applyCombatIntensity(CombatIntensity intensity) {
        stabilizer.applyCombatIntensity(intensity);
    }

    /**
     * Threat table used by the next combat-music decision.
     *
     * @return current intensity
     */
    public CombatIntensity combatIntensity() {
        return stabilizer.combatIntensity();
    }

    /**
     * Stops playback and clears session state.
     */
    public void endSession() {
        audio.stopAll(FadeReason.SESSION_END);
        resetDirectorState();
        sessionId = null;
        settled = null;
        previousSettled = null;
    }

    /**
     * Current director state.
     *
     * @return IDLE, PLAYING, LOADING_OR_GENERATING, or COOLDOWN
     */
    public MusicDirectorState state() {
        return state;
    }

    /**
     * Priority of the track currently playing or last started.
     *
     * @return AMBIENT, ELEVATED, COMBAT, or BOSS
     */
    public PlaybackPriority currentPriority() {
        return currentPriority;
    }

    /**
     * Last settled snapshot, always a real observation after the first tick.
     *
     * @return settled snapshot, or null before the first tick
     */
    public ContextSnapshot settled() {
        return settled;
    }

    /**
     * Returns whether gated combat is active.
     *
     * @return true when combat is active
     */
    public boolean inCombat() {
        return stabilizer.inCombat();
    }

    /**
     * Returns whether combat music may start or continue.
     *
     * @return true when a threat row has been met during this fight
     */
    public boolean combatMusicReady() {
        return stabilizer.combatMusicReady();
    }

    /**
     * Settings currently in effect. Queued updates apply at the next transition,
     * except a Music Frequency change during cooldown.
     *
     * @return active settings
     */
    public DirectorSettings settings() {
        return settings;
    }

    /**
     * Unpaused warm-up time accumulated this session.
     *
     * @return warm-up milliseconds
     */
    public long warmupElapsedMillis() {
        return warmupTimer.elapsedMillis();
    }

    /**
     * Unpaused cooldown time.
     *
     * @return cooldown milliseconds
     */
    public long cooldownElapsedMillis() {
        return cooldownTimer.elapsedMillis();
    }

    /**
     * Drawn cooldown duration for the current or last gap.
     *
     * @return cooldown duration milliseconds
     */
    public long cooldownDurationMillis() {
        return cooldownDurationMillis;
    }

    /**
     * Unpaused loading timeout time.
     *
     * @return loading milliseconds
     */
    public long loadingElapsedMillis() {
        return loadingTimer.elapsedMillis();
    }

    /**
     * Unpaused entry-delay time for the current start.
     *
     * @return entry delay milliseconds
     */
    public long entryDelayElapsedMillis() {
        return entryDelayTimer.elapsedMillis();
    }

    /**
     * Drawn entry delay for the current or last start.
     *
     * @return entry delay duration milliseconds
     */
    public long entryDelayDurationMillis() {
        return entryDelayDurationMillis;
    }

    /**
     * Whether a start is waiting on entry delay.
     *
     * @return true when play is deferred
     */
    public boolean waitingForEntryDelay() {
        return pendingStart != null;
    }

    /**
     * Whether combat or boss looping is requested.
     *
     * @return true when looping
     */
    public boolean looping() {
        return looping;
    }

    /**
     * Whether pause ducking is currently applied.
     *
     * @return true when ducked
     */
    public boolean ducked() {
        return ducked;
    }

    /**
     * Unpaused combat-track play time for the current combat lane track.
     *
     * @return play milliseconds
     */
    public long combatPlayElapsedMillis() {
        return combatPlayTimer.elapsedMillis();
    }

    /**
     * Unpaused post-combat re-entry cooldown time.
     *
     * @return cooldown milliseconds
     */
    public long combatReentryElapsedMillis() {
        return combatReentryTimer.elapsedMillis();
    }

    /**
     * Unpaused continuous combat-music stretch time.
     *
     * @return stretch milliseconds
     */
    public long marathonStretchElapsedMillis() {
        return marathonStretchTimer.elapsedMillis();
    }

    /**
     * Unpaused marathon combat-music breather time.
     *
     * @return breather milliseconds
     */
    public long marathonBreatherElapsedMillis() {
        return marathonBreatherTimer.elapsedMillis();
    }

    /**
     * Unpaused loop-rotation breather time.
     *
     * @return breather milliseconds
     */
    public long loopBreatherElapsedMillis() {
        return loopBreatherTimer.elapsedMillis();
    }

    @Override
    public void onPlaybackStarted(String trackId) {
        playbackEvents.add(QueuedPlaybackEvent.started(trackId));
    }

    @Override
    public void onPlaybackEnded(String trackId, PlaybackEndReason reason) {
        playbackEvents.add(QueuedPlaybackEvent.ended(trackId, reason));
    }

    private void beginSession(ContextSnapshot snapshot, StabilizerTick tick) {
        if (sessionId != null) {
            audio.stopAll(FadeReason.SESSION_END);
        }
        resetDirectorState();
        sessionId = snapshot.sessionId();
        settled = tick.settled();
        previousSettled = settled;
        warmupTimer.reset();
        idleTimer.reset();
        lastSettledChangeElapsed = 0L;
        dawnActive = isDawn(settled);
        duskActive = isDusk(settled);
        thunderstormActive = isThunderstorm(settled);
    }

    private void resetDirectorState() {
        state = MusicDirectorState.IDLE;
        paused = false;
        ducked = false;
        dead = false;
        looping = false;
        combatOrBossActive = false;
        failedAlternateAttempted = false;
        ambientArmed = false;
        warmupAmbientArmed = false;
        skippedAmbientThisTick = false;
        ambientFadeHold = false;
        deferredUndergroundFade = false;
        ambientPlayEnvironment = null;
        cooldownDurationMillis = 0L;
        entryDelayDurationMillis = 0L;
        settledIdleMillis = 0L;
        currentTrack = null;
        pendingRequest = null;
        currentPriority = PlaybackPriority.AMBIENT;
        generationRequestId = null;
        pendingStart = null;
        nextTrackSource = PlaybackLifecycleLog.SOURCE_SAVED;
        clearGenerationWait();
        playbackEvents.clear();
        warmupTimer.reset();
        cooldownTimer.reset();
        loadingTimer.reset();
        entryDelayTimer.reset();
        idleTimer.reset();
        noMatchRetryTimer.reset();
        ambientFadeTimer.reset();
        ambientPlayTimer.reset();
        resetCombatPacing();
        flagSkipFadeTimer.reset();
        flagSkipFadeActive = false;
        flagSkipAwaitingNext = false;
        flagSkipNextStartedMillis = -1L;
        allFlaggedToastPending = false;
        allFlaggedToastContext = null;
        applyPendingSettings();
    }

    private void tickTimers(boolean pausedNow) {
        warmupTimer.tick(pausedNow);
        idleTimer.tick(pausedNow);
        if (state == MusicDirectorState.COOLDOWN) {
            cooldownTimer.tick(pausedNow);
        }
        if (state == MusicDirectorState.LOADING_OR_GENERATING) {
            loadingTimer.tick(pausedNow);
        }
        if (pendingStart != null) {
            entryDelayTimer.tick(pausedNow);
            if (!pausedNow && entryDelayTimer.hasReached(entryDelayDurationMillis)) {
                commitPendingStart();
            }
        }
        if (state == MusicDirectorState.IDLE) {
            noMatchRetryTimer.tick(pausedNow);
        }
        if (ambientFadeHold) {
            ambientFadeTimer.tick(pausedNow);
            if (ambientFadeTimer.hasReached(fadeOutMillis())) {
                ambientFadeHold = false;
            }
        }
        if (state == MusicDirectorState.PLAYING
                && currentPriority == PlaybackPriority.AMBIENT
                && currentTrack != null
                && pendingStart == null) {
            ambientPlayTimer.tick(pausedNow);
        }
        if (combatPlayActive) {
            combatPlayTimer.tick(pausedNow);
        }
        if (combatReentryActive) {
            combatReentryTimer.tick(pausedNow);
        }
        if (marathonStretchActive) {
            marathonStretchTimer.tick(pausedNow);
        }
        if (marathonBreatherActive) {
            marathonBreatherTimer.tick(pausedNow);
        }
        if (loopBreatherActive) {
            loopBreatherTimer.tick(pausedNow);
        }
        if (looping && hardCombatOrBoss(currentPriority) && currentTrack != null) {
            loopPeriodTimer.tick(pausedNow);
        }
        if (finishLoopForRotation) {
            lastLoopPlayTimer.tick(pausedNow);
        }
        if (loopRotationFadeActive) {
            loopRotationFadeTimer.tick(pausedNow);
        }
        if (flagSkipFadeActive) {
            flagSkipFadeTimer.tick(pausedNow);
        }
    }

    private void applyPauseAudio(boolean pausedNow) {
        if (pausedNow && !ducked) {
            audio.setDucked(true);
            ducked = true;
        } else if (!pausedNow && ducked) {
            audio.setDucked(false);
            ducked = false;
        }
    }

    private void syncPauseAudio(boolean pausedNow) {
        audio.setDucked(pausedNow);
        ducked = pausedNow;
        paused = pausedNow;
    }

    private void applyQueuedCallbacks() {
        QueuedPlaybackEvent event;
        while ((event = playbackEvents.poll()) != null) {
            if (event.ended) {
                handlePlaybackEnded(event.trackId, event.reason);
            }
        }
    }

    private void handlePlaybackEnded(String trackId, PlaybackEndReason reason) {
        if (trackId != null) {
            String stopReason = reason == PlaybackEndReason.FAILED
                    ? "failed"
                    : (reason == null ? "ended" : reason.name());
            PlaybackLifecycleLog.stop(trackId, stopReason);
        }
        if (currentTrack == null || trackId == null || !trackId.equals(currentTrack.id())) {
            return;
        }
        if (!playerEnabled) {
            currentTrack = null;
            pendingStart = null;
            if (state == MusicDirectorState.PLAYING) {
                state = MusicDirectorState.IDLE;
            }
            return;
        }
        if (reason == PlaybackEndReason.FAILED) {
            handleFailedPlayback();
            return;
        }
        if (reason == PlaybackEndReason.STOPPED) {
            currentTrack = null;
            pendingStart = null;
            if (state == MusicDirectorState.PLAYING) {
                enterCooldown(false);
            }
            return;
        }
        currentTrack = null;
        combatPlayActive = false;
        if (hardCombatOrBoss(currentPriority)) {
            handleCombatLaneNaturalEnd();
            return;
        }
        enterCooldown(false);
    }

    private void handleCombatLaneNaturalEnd() {
        completedPlays++;
        if (finishLoopForMarathon) {
            beginMarathonBreather();
            return;
        }
        if (deferredCombatEndFade) {
            fadeCombatMusicAndCooldown(true);
            return;
        }
        if (completedPlays >= settings.combatLoopCap() || finishLoopForRotation) {
            beginLoopRotationBreather();
            return;
        }
        if (!playerEnabled) {
            currentTrack = null;
            state = MusicDirectorState.IDLE;
            return;
        }
        if (combatOrBossActive && lastLaneTrack != null) {
            PlaybackPriority lane = stabilizer.nearBoss()
                    ? PlaybackPriority.BOSS
                    : PlaybackPriority.COMBAT;
            TrackRequest request = buildRequest(lane, true);
            pendingRequest = request;
            currentPriority = lane;
            nextTrackSource = PlaybackLifecycleLog.SOURCE_SAVED;
            schedulePlay(lastLaneTrack, request, true, TransitionMode.START);
            return;
        }
        if (combatOrBossActive) {
            PlaybackPriority lane = stabilizer.nearBoss()
                    ? PlaybackPriority.BOSS
                    : PlaybackPriority.COMBAT;
            startTrack(lane, true, true, TransitionMode.START);
            return;
        }
        fadeCombatMusicAndCooldown(currentPriority == PlaybackPriority.COMBAT);
    }

    private void handleFailedPlayback() {
        library.markUnplayable(currentTrack.id());
        currentTrack = null;
        pendingStart = null;
        if (!failedAlternateAttempted) {
            failedAlternateAttempted = true;
            startTrack(currentPriority, looping, isHardPriority(currentPriority), TransitionMode.START);
            if (state == MusicDirectorState.PLAYING || pendingStart != null) {
                return;
            }
        }
        failedAlternateAttempted = false;
        enterCooldown(false);
    }

    /**
     * Starts combat or boss playback when combat is already active but the
     * start trigger was missed, including while ambient is playing.
     */
    private void recoverActiveCombatPlayback(StabilizerTick tick) {
        if (!combatOrBossActive || pendingStart != null || !warmupComplete()) {
            return;
        }
        if (loopBreatherActive || loopRotationFadeActive || deferredCombatEndFade) {
            return;
        }
        PlaybackPriority needed = hardCombatPriority(tick);
        if (combatMusicBlocked(needed)) {
            return;
        }
        if (state == MusicDirectorState.PLAYING && currentPriority == needed) {
            return;
        }
        if (state == MusicDirectorState.PLAYING && !hardCombatOrBoss(currentPriority)) {
            startTrack(needed, true, true, TransitionMode.CROSSFADE);
        }
        if ((state == MusicDirectorState.IDLE || state == MusicDirectorState.COOLDOWN)
                && currentTrack == null) {
            tryStartFromIdleOrCooldown(needed, true);
        }
    }

    private void evaluateTriggers(StabilizerTick tick) {
        List<StabilizedTrigger> triggers = tick.triggers();
        if (!tick.combatMusicReady() && !tick.nearBoss() && looping) {
            looping = false;
            audio.setLooping(false);
        }
        if (triggers.isEmpty()) {
            if (combatOrBossActive
                    && state != MusicDirectorState.PLAYING
                    && state != MusicDirectorState.LOADING_OR_GENERATING
                    && pendingStart == null
                    && warmupComplete()
                    && !loopBreatherActive
                    && !loopRotationFadeActive
                    && !deferredCombatEndFade) {
                tryStartFromIdleOrCooldown(hardCombatPriority(tick), true);
            }
            return;
        }
        for (StabilizedTrigger trigger : ordered(triggers)) {
            handleTrigger(trigger, tick);
        }
    }

    private void handleTrigger(StabilizedTrigger trigger, StabilizerTick tick) {
        if (trigger == StabilizedTrigger.COMBAT_END || trigger == StabilizedTrigger.BOSS_END) {
            handleCombatOrBossEnd();
            return;
        }
        TriggerPlan plan = planFor(trigger);
        if (plan == null) {
            return;
        }
        if (trigger == StabilizedTrigger.COMBAT_START && !tick.combatMusicReady()) {
            return;
        }
        if (state == MusicDirectorState.PLAYING || pendingStart != null) {
            maybePreempt(trigger, plan);
            return;
        }
        if (combatMusicBlocked(plan.priority) || loopBreatherActive || loopRotationFadeActive) {
            return;
        }
        if (waitingForGeneratedTrack && !plan.hard) {
            return;
        }
        if (state == MusicDirectorState.LOADING_OR_GENERATING && plan.hard) {
            cancelLoading();
        }
        tryStartFromIdleOrCooldown(plan.priority, plan.hard);
    }

    private void handleCombatOrBossEnd() {
        if (stabilizer.combatMusicReady() || stabilizer.nearBoss()) {
            return;
        }
        combatOrBossActive = false;
        if (looping) {
            looping = false;
            audio.setLooping(false);
        }
        // Fade only when combat or boss music actually took over. An unmatched
        // fight leaves the current ambient track playing.
        if ((state == MusicDirectorState.PLAYING || pendingStart != null)
                && hardCombatOrBoss(currentPriority)) {
            if (currentPriority == PlaybackPriority.COMBAT
                    && combatPlayActive
                    && !combatPlayTimer.hasReached(settings.combatMinPlayMillis())) {
                deferredCombatEndFade = true;
                LOGGER.debug("Combat end held until the minimum play floor");
                return;
            }
            fadeCombatMusicAndCooldown(currentPriority == PlaybackPriority.COMBAT);
        }
    }

    private void maybePreempt(StabilizedTrigger trigger, TriggerPlan plan) {
        if (shouldCrossfade(plan)) {
            if (combatMusicBlocked(plan.priority) || loopBreatherActive || loopRotationFadeActive) {
                return;
            }
            if (deferredCombatEndFade && plan.priority == PlaybackPriority.COMBAT) {
                deferredCombatEndFade = false;
                combatOrBossActive = true;
                looping = true;
                audio.setLooping(true);
                return;
            }
            startTrack(plan.priority, plan.loop, plan.hard, TransitionMode.CROSSFADE);
            return;
        }
        if (isStarkShift(trigger) && !combatOrBossActive) {
            if (trigger == StabilizedTrigger.UNDERGROUND_CHANGE && returnedToAmbientEnvironment()) {
                deferredUndergroundFade = false;
                LOGGER.debug("Underground change returned to the playing ambient environment");
                return;
            }
            if (trigger == StabilizedTrigger.UNDERGROUND_CHANGE && shouldDeferUndergroundFade()) {
                deferredUndergroundFade = true;
                LOGGER.debug("Underground fade deferred until the ambient play floor");
                return;
            }
            LOGGER.debug("Stark-transition preemption fired: {}", trigger);
            fadeOutToSilenceAndCooldown("ambient_shift");
            beginAmbientFadeHold();
        }
    }

    private boolean shouldDeferUndergroundFade() {
        return currentPriority == PlaybackPriority.AMBIENT
                && (state == MusicDirectorState.PLAYING || pendingStart != null)
                && !ambientPlayTimer.hasReached(AMBIENT_MIN_PLAY_MILLIS);
    }

    private boolean returnedToAmbientEnvironment() {
        return currentPriority == PlaybackPriority.AMBIENT
                && ambientPlayEnvironment != null
                && settled != null
                && ambientPlayEnvironment.equals(settled.environment());
    }

    private void maybeCompleteDeferredUndergroundFade(ContextSnapshot snapshot) {
        if (!deferredUndergroundFade) {
            return;
        }
        if (combatOrBossActive) {
            deferredUndergroundFade = false;
            return;
        }
        String original = ambientPlayEnvironment;
        if (original != null
                && (original.equals(snapshot.environment())
                        || (settled != null && original.equals(settled.environment())))) {
            deferredUndergroundFade = false;
            LOGGER.debug("Deferred underground fade cancelled after returning to {}", original);
            return;
        }
        if (ambientPlayTimer.hasReached(AMBIENT_MIN_PLAY_MILLIS)
                && (state == MusicDirectorState.PLAYING || pendingStart != null)
                && currentPriority == PlaybackPriority.AMBIENT) {
            deferredUndergroundFade = false;
            LOGGER.debug("Deferred underground fade reached the ambient play floor");
            fadeOutToSilenceAndCooldown("ambient_shift");
            beginAmbientFadeHold();
        }
    }

    /**
     * Stops the current or pending ambient start and opens the normal silence gap.
     * Same sequence combat and boss endings use.
     */
    private void fadeOutToSilenceAndCooldown(String reason) {
        pendingStart = null;
        deferredUndergroundFade = false;
        fadeOutAndStop(fadeOutMillis(), FadeReason.TRACK_END, reason);
        currentTrack = null;
        enterCooldown(false);
    }

    private void fadeOutAndStop(long durationMillis, FadeReason fadeReason, String reason) {
        PlaybackLifecycleLog.fadeOut(reason, durationMillis);
        audio.fadeOutAndStop(durationMillis, fadeReason);
    }

    private static boolean isStarkShift(StabilizedTrigger trigger) {
        return trigger == StabilizedTrigger.DIMENSION_CHANGE
                || trigger == StabilizedTrigger.UNDERGROUND_CHANGE;
    }

    /**
     * Keeps the drawn silence gap unchanged and blocks only the next ambient
     * start until the fade that just began has elapsed.
     */
    private void beginAmbientFadeHold() {
        ambientFadeHold = true;
        ambientFadeTimer.reset();
    }

    private boolean ambientFadeHoldActive() {
        return ambientFadeHold && !ambientFadeTimer.hasReached(fadeOutMillis());
    }

    private long fadeOutMillis() {
        return settings.fadeOutMillis();
    }

    /**
     * Hard starts replace an in-flight load. Resolving that load first would
     * schedule the old context and then fade it on the same tick.
     */
    private static boolean hasHardStart(StabilizerTick tick) {
        for (StabilizedTrigger trigger : tick.triggers()) {
            TriggerPlan plan = planFor(trigger);
            if (plan != null && plan.hard) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldCrossfade(TriggerPlan plan) {
        return plan.priority == PlaybackPriority.COMBAT || plan.priority == PlaybackPriority.BOSS;
    }

    private void tryStartFromIdleOrCooldown(PlaybackPriority priority, boolean hard) {
        if (state == MusicDirectorState.PLAYING || pendingStart != null) {
            return;
        }
        if (waitingForGeneratedTrack && !hard) {
            return;
        }
        if (ambientFadeHoldActive() && priority == PlaybackPriority.AMBIENT) {
            return;
        }
        if (combatMusicBlocked(priority) || loopBreatherActive || loopRotationFadeActive) {
            return;
        }
        if (state == MusicDirectorState.COOLDOWN
                && !hardCombatOrBoss(priority)
                && !cooldownTimer.hasReached(cooldownDurationMillis)) {
            return;
        }
        if (state == MusicDirectorState.IDLE && !hard && !rollSoftTrigger()) {
            skippedAmbientThisTick = true;
            return;
        }
        startTrack(priority, hardCombatOrBoss(priority), hard, TransitionMode.START);
    }

    private boolean rollSoftTrigger() {
        if (settings.musicFrequency() == MusicFrequency.CONTINUOUS) {
            return true;
        }
        return random.nextDouble() < settings.softTriggerRoll();
    }

    private void maybeFinishFlagSkipFade() {
        if (!flagSkipFadeActive || !flagSkipFadeTimer.hasReached(FLAG_SKIP_FADE_MILLIS)) {
            return;
        }
        flagSkipFadeActive = false;
        if (!playerEnabled || settled == null) {
            flagSkipAwaitingNext = false;
            return;
        }
        PlaybackPriority priority = currentPriority == null
                ? PlaybackPriority.AMBIENT
                : currentPriority;
        if (combatOrBossActive) {
            priority = stabilizer.nearBoss() ? PlaybackPriority.BOSS : PlaybackPriority.COMBAT;
        }
        startTrack(priority, hardCombatOrBoss(priority), true, TransitionMode.START);
        if (pendingStart == null
                && state != MusicDirectorState.PLAYING
                && state != MusicDirectorState.LOADING_OR_GENERATING) {
            finishFlagSkipWaitIfIdle();
        }
    }

    private void handleAllMatchingFlagged(
            TrackRequest request, boolean hard, TransitionMode mode) {
        maybeRequestGeneration(request);
        if (shouldWaitForGeneratedTrack()) {
            enterGenerationWait(null, request, hard, mode);
            return;
        }
        noteAllFlaggedToast();
        noMatchRetryTimer.reset();
        if (state != MusicDirectorState.COOLDOWN) {
            state = MusicDirectorState.IDLE;
        }
        finishFlagSkipWaitIfIdle();
    }

    private void noteAllFlaggedToast() {
        String context = settledContextKey();
        if (context != null && context.equals(allFlaggedToastContext)) {
            return;
        }
        allFlaggedToastContext = context;
        allFlaggedToastPending = true;
    }

    private String settledContextKey() {
        if (settled == null) {
            return null;
        }
        return settled.dimension() + '|' + settled.biomeId() + '|' + settled.environment()
                + '|' + settled.activity() + '|' + combatOrBossActive;
    }

    private void finishFlagSkipWaitIfIdle() {
        if (flagSkipAwaitingNext && pendingStart == null
                && state != MusicDirectorState.LOADING_OR_GENERATING) {
            flagSkipAwaitingNext = false;
        }
    }

    private void startTrack(PlaybackPriority priority, boolean loop, boolean hard, TransitionMode mode) {
        if (!playerEnabled) {
            return;
        }
        applyPendingSettings();
        TrackRequest request = buildRequest(priority, loop);
        pendingRequest = request;
        PlaybackPriority previousPriority = currentPriority;
        currentPriority = priority;
        Optional<LibraryTrack> match = library.select(request);
        if (match.isPresent()) {
            maybeRequestGeneration(request);
            if (shouldWaitForGeneratedTrack()) {
                enterGenerationWait(match.get(), request, hard, mode);
                return;
            }
            nextTrackSource = PlaybackLifecycleLog.SOURCE_SAVED;
            schedulePlay(match.get(), request, hard, mode);
            return;
        }
        if (library.lastSelectAllMatchingFlagged()) {
            handleAllMatchingFlagged(request, hard, mode);
            return;
        }
        if (canGenerate()) {
            enterLoading(request);
            return;
        }
        noMatchRetryTimer.reset();
        if (currentTrackKeepsPlaying()) {
            currentPriority = previousPriority;
            return;
        }
        if (state != MusicDirectorState.COOLDOWN) {
            state = MusicDirectorState.IDLE;
        }
        finishFlagSkipWaitIfIdle();
    }

    private boolean currentTrackKeepsPlaying() {
        return currentTrack != null && state == MusicDirectorState.PLAYING;
    }

    private void schedulePlay(LibraryTrack track, TrackRequest request, boolean hard, TransitionMode mode) {
        if (!playerEnabled) {
            return;
        }
        PlaybackOptions options = drawPlaybackOptions(request.priority(), hard, request.loop(), mode);
        entryDelayDurationMillis = options.entryDelayMillis();
        entryDelayTimer.reset();
        pendingStart = new PendingStart(track, options);
        state = MusicDirectorState.PLAYING;
        currentTrack = track;
        looping = request.loop();
        ambientArmed = false;
        if (entryDelayDurationMillis <= 0L && !paused) {
            commitPendingStart();
        }
    }

    private void commitPendingStart() {
        if (!playerEnabled || pendingStart == null) {
            return;
        }
        PendingStart start = pendingStart;
        pendingStart = null;
        library.recordPlayed(start.track.id());
        PlaybackOptions committed = withoutEntryDelay(start.options);
        if (committed.transition() == TransitionMode.CROSSFADE) {
            PlaybackLifecycleLog.crossfade(
                    start.track.id(),
                    currentPriority == null ? "crossfade" : currentPriority.name(),
                    committed.fadeInMillis());
        }
        audio.play(start.track, committed);
        audio.setLooping(committed.loop());
        currentTrack = start.track;
        PlaybackLifecycleLog.start(start.track.id(), currentPriority, nextTrackSource);
        nextTrackSource = PlaybackLifecycleLog.SOURCE_SAVED;
        state = MusicDirectorState.PLAYING;
        failedAlternateAttempted = false;
        if (currentPriority == PlaybackPriority.AMBIENT) {
            ambientPlayTimer.reset();
            ambientPlayEnvironment = settled == null ? null : settled.environment();
        }
        if (hardCombatOrBoss(currentPriority)) {
            beginCombatLanePlayback();
        }
        if (flagSkipAwaitingNext) {
            flagSkipAwaitingNext = false;
            flagSkipNextStartedMillis = clock.millis();
        }
    }

    private PlaybackOptions drawPlaybackOptions(
            PlaybackPriority priority, boolean hard, boolean loop, TransitionMode mode) {
        if (mode == TransitionMode.CROSSFADE) {
            return new PlaybackOptions(TransitionMode.CROSSFADE, interruptFadeMillis(priority), 0L, loop);
        }
        if (hard) {
            return new PlaybackOptions(
                    TransitionMode.START,
                    drawInclusive(HARD_FADE_MIN_MILLIS, HARD_FADE_MAX_MILLIS),
                    0L,
                    loop);
        }
        long fadeIn = settings.fadeInAuto()
                ? drawInclusive(AMBIENT_FADE_MIN_MILLIS, AMBIENT_FADE_MAX_MILLIS)
                : settings.fadeInMillis();
        return new PlaybackOptions(
                TransitionMode.START,
                fadeIn,
                drawInclusive(AMBIENT_DELAY_MIN_MILLIS, AMBIENT_DELAY_MAX_MILLIS),
                loop);
    }

    private TrackRequest buildRequest(PlaybackPriority priority, boolean loop) {
        boolean combat = priority == PlaybackPriority.COMBAT || stabilizer.combatMusicReady();
        boolean boss = priority == PlaybackPriority.BOSS || stabilizer.nearBoss();
        TrackLengthBucket bucket = trackLengthPolicy.choose(
                settled,
                combat,
                boss,
                settledIdleMillis,
                settings.trackLength(),
                settings.vignetteChance());
        return new TrackRequest(
                fingerprint(settled, combat, boss),
                bucket,
                priority,
                loop,
                insideNearestStructure(settled));
    }

    private void maybeRequestGeneration(TrackRequest request) {
        if (!playerEnabled || !canGenerate()) {
            return;
        }
        generationRequestId = nextRequestId();
        generation.requestAsync(request, generationRequestId);
    }

    private boolean canGenerate() {
        return settings.requestsGeneration()
                && generation.availability() == GenerationAvailability.AVAILABLE;
    }

    private void enterLoading(TrackRequest request) {
        if (!playerEnabled) {
            return;
        }
        pendingRequest = request;
        generationRequestId = nextRequestId();
        generation.requestAsync(request, generationRequestId);
        loadingTimer.reset();
        state = MusicDirectorState.LOADING_OR_GENERATING;
        ambientArmed = false;
    }

    private void handleLoadingTick() {
        if (waitingForGeneratedTrack) {
            handleGeneratedTrackWait();
            return;
        }
        if (pendingRequest != null) {
            Optional<LibraryTrack> match = library.select(pendingRequest);
            if (match.isPresent()) {
                boolean hard = isHardPriority(pendingRequest.priority());
                nextTrackSource = PlaybackLifecycleLog.SOURCE_GENERATED;
                schedulePlay(match.get(), pendingRequest, hard, TransitionMode.START);
                return;
            }
        }
        if (generationInFlight()) {
            return;
        }
        if (loadingTimer.hasReached(LOADING_TIMEOUT_MILLIS)) {
            cancelLoading();
            enterCooldown(false);
        }
    }

    /**
     * Waits for a passed eligible roll. The saved match stays unused until the
     * new track arrives, generation fails, or the lane timeout elapses.
     */
    private void handleGeneratedTrackWait() {
        if (!generationInFlight()) {
            playGeneratedOrFallback();
            return;
        }
        if (loadingTimer.hasReached(generationWaitTimeoutMillis())) {
            playSavedFallback(false, true);
        }
    }

    private void playGeneratedOrFallback() {
        LibraryTrack generated = selectPendingMatch();
        if (generated != null
                && (fallbackTrack == null || !generated.id().equals(fallbackTrack.id()))) {
            nextTrackSource = PlaybackLifecycleLog.SOURCE_GENERATED;
            playResolvedTrack(generated);
            return;
        }
        playSavedFallback(true, false);
    }

    private void playSavedFallback(boolean generationFinished, boolean timedOut) {
        LibraryTrack saved = fallbackTrack != null ? fallbackTrack : selectPendingMatch();
        if (saved != null && library.lastSelectAllMatchingFlagged() && fallbackTrack == null) {
            saved = null;
        }
        if (saved != null) {
            if (timedOut) {
                PlaybackLifecycleLog.generationWaitTimeoutFallback(saved.id());
            } else {
                PlaybackLifecycleLog.generationWaitFallback(saved.id());
            }
            nextTrackSource = PlaybackLifecycleLog.SOURCE_SAVED;
            playResolvedTrack(saved);
            return;
        }
        waitingForGeneratedTrack = false;
        fallbackTrack = null;
        if (library.lastSelectAllMatchingFlagged()) {
            noteAllFlaggedToast();
        }
        if (generationFinished) {
            cancelLoading();
            enterCooldown(false);
        }
        finishFlagSkipWaitIfIdle();
    }

    private void playResolvedTrack(LibraryTrack track) {
        TrackRequest request = pendingRequest;
        boolean hard = waitHard;
        TransitionMode mode = waitMode == null ? TransitionMode.START : waitMode;
        clearGenerationWait();
        if (request == null) {
            return;
        }
        schedulePlay(track, request, hard, mode);
    }

    private LibraryTrack selectPendingMatch() {
        if (pendingRequest == null) {
            return null;
        }
        return library.select(pendingRequest).orElse(null);
    }

    private long generationWaitTimeoutMillis() {
        if (pendingRequest != null && pendingRequest.priority() == PlaybackPriority.COMBAT) {
            return settings.combatGenerationWaitMillis();
        }
        return AMBIENT_BOSS_GENERATION_WAIT_MILLIS;
    }

    private boolean shouldWaitForGeneratedTrack() {
        return generation instanceof GenerationBudgetGate gate
                && gate.lastRequestSent()
                && gate.inFlight();
    }

    private void enterGenerationWait(
            LibraryTrack saved, TrackRequest request, boolean hard, TransitionMode mode) {
        pendingRequest = request;
        fallbackTrack = saved;
        waitHard = hard;
        waitMode = mode;
        waitingForGeneratedTrack = true;
        loadingTimer.reset();
        state = MusicDirectorState.LOADING_OR_GENERATING;
        ambientArmed = false;
        PlaybackLifecycleLog.generationWait(
                request == null ? currentPriority : request.priority(),
                generationWaitTimeoutMillis());
    }

    private void clearGenerationWait() {
        waitingForGeneratedTrack = false;
        fallbackTrack = null;
        waitHard = false;
        waitMode = null;
    }

    /**
     * Production generation is wrapped by {@link GenerationBudgetGate}, which
     * stays in flight until the Stability request, optional LLM prompt call, or
     * Stable Audio poll finishes or hits its HTTP/poll timeout. The director
     * must not cancel or re-fire while that lock is held.
     */
    private boolean generationInFlight() {
        return generation instanceof GenerationBudgetGate gate && gate.inFlight();
    }

    private void cancelLoading() {
        if (generationRequestId != null) {
            generation.cancel(generationRequestId);
            generationRequestId = null;
        }
        loadingTimer.reset();
        clearGenerationWait();
    }

    private void enterCooldown(boolean combatExitZero) {
        applyPendingSettings();
        pendingStart = null;
        currentTrack = null;
        if (combatExitZero || combatOrBossActive) {
            cooldownDurationMillis = 0L;
        } else {
            cooldownDurationMillis = pacingPolicy.drawSilenceGapMillis(settings.musicFrequency());
        }
        cooldownTimer.reset();
        state = MusicDirectorState.COOLDOWN;
        ambientArmed = false;
        if (cooldownDurationMillis <= 0L) {
            enterIdle();
        }
    }

    private void enterIdle() {
        state = MusicDirectorState.IDLE;
        cooldownTimer.reset();
        noMatchRetryTimer.reset();
        ambientArmed = true;
    }

    private void maybeAmbientNudge() {
        if (previousSettled == null || settled == null) {
            return;
        }
        boolean dawnStart = isDawn(settled) && !dawnActive;
        boolean duskStart = isDusk(settled) && !duskActive;
        boolean thunderStart = isThunderstorm(settled) && !thunderstormActive;
        dawnActive = isDawn(settled);
        duskActive = isDusk(settled);
        thunderstormActive = isThunderstorm(settled);
        rollAmbientMoment(dawnStart);
        rollAmbientMoment(duskStart);
        rollAmbientMoment(thunderStart);
    }

    private void rollAmbientMoment(boolean started) {
        if (!started || ambientFadeHoldActive() || combatSilenceActive()) {
            return;
        }
        if (state != MusicDirectorState.IDLE || pendingStart != null) {
            return;
        }
        skippedAmbientThisTick = true;
        if (random.nextDouble() < settings.ambientNudgeChance()) {
            startTrack(PlaybackPriority.AMBIENT, false, false, TransitionMode.START);
        }
    }

    private void maybeAmbientIdleStart() {
        if (!ambientArmed || skippedAmbientThisTick || ambientFadeHoldActive()) {
            return;
        }
        if (state != MusicDirectorState.IDLE || pendingStart != null || combatOrBossActive
                || combatSilenceActive()) {
            return;
        }
        ambientArmed = false;
        startTrack(PlaybackPriority.AMBIENT, false, false, TransitionMode.START);
    }

    private void maybeNoMatchRetry() {
        if (state != MusicDirectorState.IDLE || pendingStart != null || skippedAmbientThisTick) {
            return;
        }
        if (ambientFadeHoldActive() || combatOrBossActive || combatSilenceActive()) {
            return;
        }
        if (noMatchRetryTimer.hasReached(NO_MATCH_RETRY_MILLIS) && currentTrack == null) {
            startTrack(PlaybackPriority.AMBIENT, false, false, TransitionMode.START);
        }
    }

    private void updateIdleClock(StabilizerTick tick) {
        if (previousSettled != null && settledChanged(previousSettled, tick.settled())) {
            settledIdleMillis = 0L;
            lastSettledChangeElapsed = idleTimer.elapsedMillis();
            return;
        }
        settledIdleMillis = idleTimer.elapsedMillis() - lastSettledChangeElapsed;
    }

    private void handleDeath() {
        stabilizer.resetCombat();
        combatOrBossActive = stabilizer.nearBoss();
        if (dead) {
            return;
        }
        dead = true;
        pendingStart = null;
        if (state == MusicDirectorState.PLAYING || currentTrack != null) {
            fadeOutAndStop(DEATH_FADE_MILLIS, FadeReason.HARD_STOP, "death");
        }
        if (state == MusicDirectorState.LOADING_OR_GENERATING) {
            cancelLoading();
        }
        clearGenerationWait();
        currentTrack = null;
        looping = false;
        audio.setLooping(false);
        resetCombatPacing();
        currentPriority = PlaybackPriority.AMBIENT;
        state = MusicDirectorState.IDLE;
        ambientArmed = false;
    }

    private void applyPendingSettings() {
        if (pendingSettings == null) {
            return;
        }
        settings = pendingSettings;
        pendingSettings = null;
    }

    /**
     * A frequency change during an in-progress silence gap must take effect
     * immediately. Otherwise a sparse draw can outlast the frequent maximum
     * after the player switches to frequent.
     */
    private void maybeRetuneCooldownForFrequency() {
        if (state != MusicDirectorState.COOLDOWN || pendingSettings == null) {
            return;
        }
        if (pendingSettings.musicFrequency() == settings.musicFrequency()) {
            return;
        }
        applyPendingSettings();
        if (combatOrBossActive) {
            cooldownDurationMillis = 0L;
            enterIdle();
            return;
        }
        cooldownDurationMillis = pacingPolicy.drawSilenceGapMillis(settings.musicFrequency());
        if (cooldownDurationMillis <= 0L || cooldownTimer.hasReached(cooldownDurationMillis)) {
            enterIdle();
        }
    }

    private boolean warmupComplete() {
        return warmupTimer.hasReached(settings.warmupMillis());
    }

    private static TriggerPlan planFor(StabilizedTrigger trigger) {
        return switch (trigger) {
            case COMBAT_START -> new TriggerPlan(PlaybackPriority.COMBAT, true, true);
            case BOSS_START -> new TriggerPlan(PlaybackPriority.BOSS, true, true);
            case DIMENSION_CHANGE, STRUCTURE_DISCOVERY ->
                    new TriggerPlan(PlaybackPriority.ELEVATED, true, false);
            case BIOME_CHANGE, UNDERGROUND_CHANGE, ACTIVITY_CHANGE ->
                    new TriggerPlan(PlaybackPriority.AMBIENT, false, false);
            case COMBAT_END, BOSS_END -> null;
        };
    }

    private static List<StabilizedTrigger> ordered(List<StabilizedTrigger> triggers) {
        List<StabilizedTrigger> copy = new ArrayList<>(triggers);
        copy.sort((left, right) -> Integer.compare(rank(right), rank(left)));
        return copy;
    }

    private static int rank(StabilizedTrigger trigger) {
        return switch (trigger) {
            case BOSS_START -> 5;
            case COMBAT_START -> 4;
            case DIMENSION_CHANGE -> 3;
            case STRUCTURE_DISCOVERY -> 2;
            default -> 1;
        };
    }

    private static PlaybackPriority hardCombatPriority(StabilizerTick tick) {
        return tick.nearBoss() ? PlaybackPriority.BOSS : PlaybackPriority.COMBAT;
    }

    private static boolean hardCombatOrBoss(PlaybackPriority priority) {
        return priority == PlaybackPriority.COMBAT || priority == PlaybackPriority.BOSS;
    }

    private static boolean isHardPriority(PlaybackPriority priority) {
        return priority == PlaybackPriority.COMBAT
                || priority == PlaybackPriority.BOSS
                || priority == PlaybackPriority.ELEVATED;
    }

    private static boolean isDead(ContextSnapshot snapshot) {
        if (snapshot.health() <= 0.0f) {
            return true;
        }
        String activity = snapshot.activity();
        return "dead".equals(activity) || "spectator".equals(activity) || "dying".equals(activity);
    }

    private static boolean settledChanged(ContextSnapshot previous, ContextSnapshot current) {
        return !previous.dimension().equals(current.dimension())
                || !previous.biomeId().equals(current.biomeId())
                || previous.underground() != current.underground()
                || !previous.activity().equals(current.activity())
                || !previous.timeOfDay().equals(current.timeOfDay())
                || !previous.weather().equals(current.weather());
    }

    private static boolean isDawn(ContextSnapshot snapshot) {
        return snapshot != null && "dawn".equals(snapshot.timeOfDay());
    }

    private static boolean isDusk(ContextSnapshot snapshot) {
        return snapshot != null && "dusk".equals(snapshot.timeOfDay());
    }

    private static boolean isThunderstorm(ContextSnapshot snapshot) {
        if (snapshot == null) {
            return false;
        }
        String weather = snapshot.weather();
        return "thunder".equals(weather) || "thunderstorm".equals(weather);
    }

    private static ContextFingerprint fingerprint(ContextSnapshot snapshot, boolean combat, boolean boss) {
        String structureId = nearestStructureId(snapshot);
        return new ContextFingerprint(
                snapshot.dimension(),
                snapshot.biomeId(),
                snapshot.biomeTags(),
                snapshot.underground(),
                snapshot.timeOfDay(),
                snapshot.weather(),
                snapshot.activity(),
                combat,
                boss,
                structureId,
                snapshot.bossEntityId(),
                snapshot.environment(),
                (double) snapshot.biomeTemperature(),
                snapshot.biomePrecipitation(),
                snapshot.bossBarVisible(),
                snapshot.highAltitude(),
                snapshot.sheltered(),
                snapshot.deepUnderground(),
                snapshot.nearSettlement(),
                snapshot.raidActive(),
                snapshot.inDanger(),
                snapshot.dangerReason(),
                snapshot.moonPhase());
    }

    /**
     * Names the structure the player is inside, otherwise the nearest sighting.
     * The snapshot list is ordered with {@link StructureSighting#NEAREST_FIRST}
     * before the first id is read. Unavailable structure data stays {@code null}.
     */
    private static String nearestStructureId(ContextSnapshot snapshot) {
        StructureSighting nearest = nearestStructure(snapshot);
        return nearest == null ? null : nearest.structureId();
    }

    /**
     * True when the nearest fingerprint structure has distance {@code 0}.
     */
    private static boolean insideNearestStructure(ContextSnapshot snapshot) {
        StructureSighting nearest = nearestStructure(snapshot);
        return nearest != null && nearest.distance() == 0.0d;
    }

    private static StructureSighting nearestStructure(ContextSnapshot snapshot) {
        if (!snapshot.structureDataAvailable() || snapshot.structures().isEmpty()) {
            return null;
        }
        List<StructureSighting> ordered = new ArrayList<>(snapshot.structures());
        ordered.sort(StructureSighting.NEAREST_FIRST);
        return ordered.get(0);
    }

    private long interruptFadeMillis(PlaybackPriority priority) {
        if (priority == PlaybackPriority.BOSS) {
            return drawInclusive(BOSS_INTERRUPT_FADE_MIN_MILLIS, BOSS_INTERRUPT_FADE_MAX_MILLIS);
        }
        if (priority == PlaybackPriority.COMBAT) {
            return drawInclusive(COMBAT_INTERRUPT_FADE_MIN_MILLIS, COMBAT_INTERRUPT_FADE_MAX_MILLIS);
        }
        return fadeOutMillis();
    }

    private long drawInclusive(long minMillis, long maxMillis) {
        int span = (int) (maxMillis - minMillis);
        return minMillis + random.nextInt(span + 1);
    }

    private static PlaybackOptions withoutEntryDelay(PlaybackOptions options) {
        if (options.entryDelayMillis() == 0L) {
            return options;
        }
        return new PlaybackOptions(
                options.transition(),
                options.fadeInMillis(),
                0L,
                options.loop());
    }

    private String nextRequestId() {
        return "gen-" + clock.millis() + "-" + random.nextInt(1_000_000);
    }

    private void resetCombatPacing() {
        deferredCombatEndFade = false;
        finishLoopForRotation = false;
        finishLoopForMarathon = false;
        loopRotationFadeActive = false;
        loopBreatherActive = false;
        marathonBreatherActive = false;
        combatReentryActive = false;
        marathonStretchActive = false;
        combatPlayActive = false;
        completedPlays = 0;
        observedWraps = 0;
        observedLoopMillis = 0L;
        loopThreeTimingLogged = false;
        loopBreatherDurationMillis = 0L;
        lastLaneTrackId = null;
        lastLaneTrack = null;
        rotationLane = null;
        combatPlayTimer.reset();
        combatReentryTimer.reset();
        marathonStretchTimer.reset();
        marathonBreatherTimer.reset();
        loopBreatherTimer.reset();
        lastLoopPlayTimer.reset();
        loopPeriodTimer.reset();
        loopRotationFadeTimer.reset();
        flagSkipFadeTimer.reset();
        flagSkipFadeActive = false;
        flagSkipAwaitingNext = false;
        flagSkipNextStartedMillis = -1L;
        allFlaggedToastPending = false;
        allFlaggedToastContext = null;
    }

    private void beginCombatLanePlayback() {
        boolean sameTrack = currentTrack != null
                && lastLaneTrackId != null
                && lastLaneTrackId.equals(currentTrack.id());
        if (!sameTrack) {
            completedPlays = 0;
            observedWraps = 0;
            observedLoopMillis = 0L;
            loopThreeTimingLogged = false;
            loopPeriodTimer.reset();
        }
        finishLoopForRotation = false;
        finishLoopForMarathon = false;
        if (currentTrack != null) {
            lastLaneTrackId = currentTrack.id();
            lastLaneTrack = currentTrack;
        }
        if (currentPriority == PlaybackPriority.COMBAT) {
            combatPlayActive = true;
            combatPlayTimer.reset();
            combatReentryActive = false;
            if (!marathonStretchActive) {
                marathonStretchActive = true;
                marathonStretchTimer.reset();
            }
        } else {
            combatPlayActive = false;
        }
        maybeStopLoopingAtCap();
    }

    private void noteCompletedLoopWraps() {
        if (!hardCombatOrBoss(currentPriority) || currentTrack == null || pendingStart != null) {
            return;
        }
        int wraps = audio.snapshot().completedLoops();
        if (wraps > observedWraps) {
            for (int completed = observedWraps + 1; completed <= wraps; completed++) {
                PlaybackLifecycleLog.loopWrap(currentTrack.id(), completed);
            }
            boolean enteredLoopThree = observedWraps < 2 && wraps >= 2;
            completedPlays += wraps - observedWraps;
            observedWraps = wraps;
            rememberObservedLoopLength();
            if (enteredLoopThree) {
                logLoopThreeTiming();
            }
        }
    }

    private void rememberObservedLoopLength() {
        // Wrap-to-wrap elapsed time on the injected monotonic clock is the loop
        // length. OpenAL streaming position only covers a small queued buffer.
        long observed = loopPeriodTimer.elapsedMillis();
        if (observed > 0L) {
            observedLoopMillis = observed;
        }
        loopPeriodTimer.reset();
    }

    private void logLoopThreeTiming() {
        if (loopThreeTimingLogged || currentTrack == null) {
            return;
        }
        loopThreeTimingLogged = true;
        PlaybackLifecycleLog.loopThree(currentTrack.id(), lastLoopLengthMillis(), fadeOutMillis());
    }

    private long lastLoopLengthMillis() {
        if (observedLoopMillis > 0L) {
            return observedLoopMillis;
        }
        return currentTrack == null ? 0L : currentTrack.durationMillis();
    }

    private void maybeStopLoopingAtCap() {
        if (!looping || !hardCombatOrBoss(currentPriority) || currentTrack == null) {
            return;
        }
        if (completedPlays + 1 >= settings.combatLoopCap()) {
            if (!finishLoopForRotation) {
                lastLoopPlayTimer.reset();
            }
            finishLoopForRotation = true;
            looping = false;
            audio.setLooping(false);
        }
    }

    private void maybeFinishLoopForMarathon() {
        if (finishLoopForMarathon || !marathonStretchActive) {
            return;
        }
        if (currentPriority != PlaybackPriority.COMBAT || currentTrack == null) {
            return;
        }
        if (!marathonStretchTimer.hasReached(settings.combatMarathonMillis())) {
            return;
        }
        finishLoopForMarathon = true;
        looping = false;
        audio.setLooping(false);
        LOGGER.debug("Combat marathon stretch reached; finishing the active loop");
    }

    private void maybeCompleteDeferredCombatFade() {
        if (!deferredCombatEndFade) {
            return;
        }
        if (combatOrBossActive) {
            // Keep the hold flag so maybePreempt can resume the current track.
            return;
        }
        if (combatPlayTimer.hasReached(settings.combatMinPlayMillis())
                && (state == MusicDirectorState.PLAYING || pendingStart != null)
                && currentPriority == PlaybackPriority.COMBAT) {
            fadeCombatMusicAndCooldown(true);
        }
    }

    private void maybeCompleteLoopBreather() {
        if (!loopBreatherActive || !loopBreatherTimer.hasReached(loopBreatherDurationMillis)) {
            return;
        }
        if (!playerEnabled) {
            return;
        }
        loopBreatherActive = false;
        if (!combatOrBossActive || rotationLane == null) {
            rotationLane = null;
            if (!combatOrBossActive && currentPriority == PlaybackPriority.COMBAT) {
                combatReentryActive = true;
                combatReentryTimer.reset();
                PlaybackLifecycleLog.combatCooldown(
                        "reentry", settings.combatReentryCooldownMillis());
            }
            return;
        }
        PlaybackPriority lane = stabilizer.nearBoss() ? PlaybackPriority.BOSS : rotationLane;
        startRotatedLaneTrack(lane);
        rotationLane = null;
    }

    private void maybeCompleteMarathonBreather() {
        if (!marathonBreatherActive) {
            return;
        }
        if (!marathonBreatherTimer.hasReached(settings.combatMarathonBreatherMillis())) {
            return;
        }
        marathonBreatherActive = false;
        marathonStretchActive = false;
        marathonStretchTimer.reset();
    }

    private boolean combatSilenceActive() {
        return loopBreatherActive || loopRotationFadeActive || marathonBreatherActive;
    }

    private boolean combatMusicBlocked(PlaybackPriority priority) {
        if (priority == PlaybackPriority.BOSS) {
            return false;
        }
        if (priority != PlaybackPriority.COMBAT) {
            return false;
        }
        if (marathonBreatherActive
                && !marathonBreatherTimer.hasReached(settings.combatMarathonBreatherMillis())) {
            return true;
        }
        return combatReentryActive
                && !combatReentryTimer.hasReached(settings.combatReentryCooldownMillis());
    }

    private void fadeCombatMusicAndCooldown(boolean startReentry) {
        deferredCombatEndFade = false;
        finishLoopForRotation = false;
        finishLoopForMarathon = false;
        loopRotationFadeActive = false;
        combatPlayActive = false;
        marathonStretchActive = false;
        fadeOutToSilenceAndCooldown("combat_end");
        if (startReentry) {
            combatReentryActive = true;
            combatReentryTimer.reset();
            PlaybackLifecycleLog.combatCooldown(
                    "reentry", settings.combatReentryCooldownMillis());
        }
    }

    private void maybeFadeLastLoopForRotation() {
        if (!finishLoopForRotation || loopRotationFadeActive || currentTrack == null) {
            return;
        }
        if (state != MusicDirectorState.PLAYING || !audio.snapshot().playing()) {
            return;
        }
        if (remainingLastLoopMillis() > fadeOutMillis()) {
            return;
        }
        beginLoopRotationFade();
    }

    private long remainingLastLoopMillis() {
        long loopLength = lastLoopLengthMillis();
        if (loopLength <= 0L) {
            return 0L;
        }
        return Math.max(0L, loopLength - lastLoopPlayTimer.elapsedMillis());
    }

    private void beginLoopRotationFade() {
        finishLoopForRotation = false;
        combatPlayActive = false;
        pendingStart = null;
        looping = false;
        audio.setLooping(false);
        fadeOutAndStop(fadeOutMillis(), FadeReason.TRACK_END, "loop_rotation");
        currentTrack = null;
        rotationLane = currentPriority;
        loopRotationFadeActive = true;
        loopRotationFadeTimer.reset();
        state = MusicDirectorState.IDLE;
        long breather = loopRotationBreatherMillis();
        PlaybackLifecycleLog.loopCapRotation(currentPriority, breather);
        PlaybackLifecycleLog.combatCooldown("loop_rotation", breather);
    }

    private void maybeCompleteLoopRotationFade() {
        if (!loopRotationFadeActive || !loopRotationFadeTimer.hasReached(fadeOutMillis())) {
            return;
        }
        loopRotationFadeActive = false;
        startLoopRotationBreather();
    }

    private void beginLoopRotationBreather() {
        finishLoopForRotation = false;
        combatPlayActive = false;
        pendingStart = null;
        looping = false;
        audio.setLooping(false);
        if (audio.snapshot().playing()) {
            beginLoopRotationFade();
            return;
        }
        fadeOutAndStop(fadeOutMillis(), FadeReason.TRACK_END, "loop_rotation");
        currentTrack = null;
        rotationLane = currentPriority;
        state = MusicDirectorState.IDLE;
        long breather = loopRotationBreatherMillis();
        PlaybackLifecycleLog.loopCapRotation(currentPriority, breather);
        PlaybackLifecycleLog.combatCooldown("loop_rotation", breather);
        startLoopRotationBreather();
    }

    private void startLoopRotationBreather() {
        loopBreatherDurationMillis = loopRotationBreatherMillis();
        loopBreatherActive = true;
        loopBreatherTimer.reset();
        state = MusicDirectorState.IDLE;
    }

    private long loopRotationBreatherMillis() {
        return currentPriority == PlaybackPriority.BOSS
                ? BOSS_LOOP_BREATHER_MILLIS
                : COMBAT_LOOP_BREATHER_MILLIS;
    }

    private void beginMarathonBreather() {
        finishLoopForMarathon = false;
        combatPlayActive = false;
        marathonStretchActive = false;
        pendingStart = null;
        looping = false;
        audio.setLooping(false);
        fadeOutAndStop(fadeOutMillis(), FadeReason.TRACK_END, "marathon_breather");
        currentTrack = null;
        marathonBreatherActive = true;
        marathonBreatherTimer.reset();
        state = MusicDirectorState.IDLE;
        PlaybackLifecycleLog.combatCooldown(
                "marathon_breather", settings.combatMarathonBreatherMillis());
    }

    private void startRotatedLaneTrack(PlaybackPriority lane) {
        if (!playerEnabled) {
            return;
        }
        applyPendingSettings();
        TrackRequest request = buildRequest(lane, true);
        pendingRequest = request;
        currentPriority = lane;
        Optional<LibraryTrack> match = library.select(request);
        boolean alternate = match.isPresent()
                && (lastLaneTrackId == null || !lastLaneTrackId.equals(match.get().id()));
        if (alternate) {
            nextTrackSource = PlaybackLifecycleLog.SOURCE_SAVED;
            schedulePlay(match.get(), request, true, TransitionMode.START);
            return;
        }
        if (canGenerate()) {
            maybeRequestGeneration(request);
            if (shouldWaitForGeneratedTrack()) {
                LibraryTrack fallback = match.orElse(rotationFallbackTrack(lane));
                if (fallback != null) {
                    enterGenerationWait(fallback, request, true, TransitionMode.START);
                    return;
                }
            }
            if (match.isEmpty()) {
                enterLoading(request);
                return;
            }
        }
        LibraryTrack replay = match.orElse(rotationFallbackTrack(lane));
        if (replay != null) {
            nextTrackSource = PlaybackLifecycleLog.SOURCE_SAVED;
            schedulePlay(replay, request, true, TransitionMode.START);
            return;
        }
        if (state != MusicDirectorState.COOLDOWN) {
            state = MusicDirectorState.IDLE;
        }
    }

    private LibraryTrack rotationFallbackTrack(PlaybackPriority priority) {
        if (!hardCombatOrBoss(priority) || lastLaneTrack == null) {
            return null;
        }
        return lastLaneTrack;
    }

    private static final class TriggerPlan {
        private final PlaybackPriority priority;
        private final boolean hard;
        private final boolean loop;

        private TriggerPlan(PlaybackPriority priority, boolean hard, boolean loop) {
            this.priority = priority;
            this.hard = hard;
            this.loop = loop;
        }
    }

    private static final class PendingStart {
        private final LibraryTrack track;
        private final PlaybackOptions options;

        private PendingStart(LibraryTrack track, PlaybackOptions options) {
            this.track = track;
            this.options = options;
        }
    }

    private static final class QueuedPlaybackEvent {
        private final String trackId;
        private final PlaybackEndReason reason;
        private final boolean ended;

        private QueuedPlaybackEvent(String trackId, PlaybackEndReason reason, boolean ended) {
            this.trackId = trackId;
            this.reason = reason;
            this.ended = ended;
        }

        private static QueuedPlaybackEvent started(String trackId) {
            return new QueuedPlaybackEvent(trackId, null, false);
        }

        private static QueuedPlaybackEvent ended(String trackId, PlaybackEndReason reason) {
            return new QueuedPlaybackEvent(trackId, reason, true);
        }
    }
}
