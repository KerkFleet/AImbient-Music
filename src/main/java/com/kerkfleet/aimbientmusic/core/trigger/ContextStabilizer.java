package com.kerkfleet.aimbientmusic.core.trigger;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Trailing-edge stabilizer for music-trigger context.
 *
 * One eligibility decision is made per signal. A candidate becomes settled
 * only after it has held for its drawn dwell. Reverting to the settled value
 * cancels the candidate. The settled snapshot is always a real observation,
 * never a mix of old and new fields.
 *
 * Environment changes, including surface and underwater, reuse the underground
 * candidate: one fixed 10 s pause-aware dwell. Returning to the settled
 * environment before that dwell ends cancels the candidate and emits nothing.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ContextStabilizer {

    static final long BIOME_DWELL_MIN_MILLIS = 8_000L;
    static final long BIOME_DWELL_MAX_MILLIS = 18_000L;
    static final long BIOME_RECENT_DWELL_MIN_MILLIS = 16_000L;
    static final long BIOME_RECENT_DWELL_MAX_MILLIS = 28_000L;
    static final long UNDERGROUND_DWELL_MILLIS = 10_000L;
    static final long UNDERGROUND_DWELL_MIN_MILLIS = UNDERGROUND_DWELL_MILLIS;
    static final long UNDERGROUND_DWELL_MAX_MILLIS = UNDERGROUND_DWELL_MILLIS;
    static final long ACTIVITY_DWELL_MIN_MILLIS = 4_000L;
    static final long ACTIVITY_DWELL_MAX_MILLIS = 7_000L;
    static final long RECENT_BIOME_WINDOW_MILLIS = 180_000L;
    static final long COMBAT_DAMAGE_WINDOW_MILLIS = 3_000L;
    static final long COMBAT_EXIT_QUIET_MILLIS = 5_000L;
    static final long BOSS_HOLD_MILLIS = 5_000L;
    static final long BOSS_EXIT_QUIET_MILLIS = 8_000L;
    static final int STRUCTURE_LRU_CAPACITY = 64;

    private static final Logger LOGGER = LogManager.getLogger(ContextStabilizer.class);

    private final Clock clock;
    private final Random random;
    private final PauseAwareTimer sessionClock;
    private final PauseAwareTimer combatQuietTimer;
    private final PauseAwareTimer bossHoldTimer;
    private final PauseAwareTimer bossQuietTimer;
    private final Map<String, Long> biomeLastSettledElapsed = new HashMap<>();
    private final LinkedHashMap<String, Boolean> structureKeys =
            new LinkedHashMap<>(STRUCTURE_LRU_CAPACITY, 0.75f, true);

    private ContextSnapshot settled;
    private ContextSnapshot lastObserved;
    private String sessionId;
    private String acceptedBiome;
    private String acceptedEnvironment;
    private boolean acceptedUnderground;
    private String acceptedActivity;
    private String acceptedDimension;
    private String acceptedTimeOfDay;
    private String acceptedWeather;
    private DwellCandidate biomeCandidate;
    private DwellCandidate undergroundCandidate;
    private DwellCandidate activityCandidate;
    private boolean inCombat;
    private boolean combatMusicReady;
    private boolean combatHoldActive;
    private boolean nearBoss;
    private CombatIntensity combatIntensity;
    private final Map<Integer, PauseAwareTimer> engagementTimers = new HashMap<>();
    private boolean structureTriggersEnabled = true;
    private boolean structureDataMissingLogged;
    private boolean structureDataRecoveredLogged;
    private boolean structureDataWasMissing;

    /**
     * Creates a stabilizer with injected clock and random source.
     *
     * @param clock  monotonic clock
     * @param random source for jittered dwell draws
     */
    public ContextStabilizer(Clock clock, Random random) {
        this(clock, random, CombatIntensity.DEFAULT);
    }

    /**
     * Creates a stabilizer with an explicit combat-music intensity.
     *
     * @param clock      monotonic clock
     * @param random     source for jittered dwell draws
     * @param intensity  threat table; {@code null} uses the default
     */
    public ContextStabilizer(Clock clock, Random random, CombatIntensity intensity) {
        this.clock = Objects.requireNonNull(clock, "clock cannot be null");
        this.random = Objects.requireNonNull(random, "random cannot be null");
        this.combatIntensity = intensity == null ? CombatIntensity.DEFAULT : intensity;
        this.sessionClock = new PauseAwareTimer(clock);
        this.combatQuietTimer = new PauseAwareTimer(clock);
        this.bossHoldTimer = new PauseAwareTimer(clock);
        this.bossQuietTimer = new PauseAwareTimer(clock);
    }

    /**
     * Applies a new threat table at the next combat decision. Current combat
     * music is left running.
     *
     * @param intensity threat table; {@code null} uses the default
     */
    public void applyCombatIntensity(CombatIntensity intensity) {
        this.combatIntensity = intensity == null ? CombatIntensity.DEFAULT : intensity;
    }

    /**
     * Threat table used by the next combat-music decision.
     *
     * @return current intensity
     */
    public CombatIntensity combatIntensity() {
        return combatIntensity;
    }

    /**
     * Observes one snapshot and returns the settled context plus new triggers.
     *
     * @param snapshot current observation
     * @return tick result
     */
    public StabilizerTick tick(ContextSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot cannot be null");
        List<StabilizedTrigger> triggers = new ArrayList<>();
        boolean paused = snapshot.paused();
        sessionClock.tick(paused);

        if (settled == null || !snapshot.sessionId().equals(sessionId)) {
            beginSession(snapshot);
            lastObserved = snapshot;
            return result(triggers);
        }

        lastObserved = snapshot;
        if (!snapshot.dimension().equals(acceptedDimension)) {
            adoptDimensionBaseline(snapshot, triggers);
            return result(triggers);
        }

        if (playerDead(snapshot)) {
            resetCombat();
            settleImmediateFields(snapshot);
            updateBiome(snapshot, paused, triggers);
            updateUnderground(snapshot, paused, triggers);
            updateActivity(snapshot, paused, triggers);
            updateBoss(snapshot, paused, triggers);
            updateStructures(snapshot, triggers);
            commitSettledIfObservationMatches();
            rememberSettledBiome();
            return result(triggers);
        }

        settleImmediateFields(snapshot);
        updateBiome(snapshot, paused, triggers);
        updateUnderground(snapshot, paused, triggers);
        updateActivity(snapshot, paused, triggers);
        updateCombat(snapshot, paused, triggers);
        updateBoss(snapshot, paused, triggers);
        updateStructures(snapshot, triggers);
        commitSettledIfObservationMatches();
        rememberSettledBiome();
        return result(triggers);
    }

    /**
     * Returns the last committed real snapshot, or null before the first tick.
     *
     * @return settled snapshot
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
        return inCombat;
    }

    /**
     * Returns whether combat music may start or continue.
     *
     * @return true when a threat row has been met during this fight
     */
    public boolean combatMusicReady() {
        return combatMusicReady;
    }

    /**
     * Returns whether a debounced boss encounter is active.
     *
     * @return true when boss is active
     */
    public boolean nearBoss() {
        return nearBoss;
    }

    /**
     * Marks whether the director is still holding a combat-end fade.
     * Cancel-eligible damage may resume combat only while that hold is active.
     *
     * @param active true while the minimum-play hold is pending
     */
    public void setCombatHoldActive(boolean active) {
        this.combatHoldActive = active;
    }

    /**
     * Clears combat state, combat-music readiness, engagement timers, the
     * quiet-wait clock, and the combat-end hold. Death and respawn start the
     * next fight from zero.
     */
    public void resetCombat() {
        inCombat = false;
        combatMusicReady = false;
        combatHoldActive = false;
        engagementTimers.clear();
        combatQuietTimer.reset();
    }

    private void beginSession(ContextSnapshot snapshot) {
        sessionId = snapshot.sessionId();
        settled = snapshot;
        acceptedBiome = snapshot.biomeId();
        acceptedEnvironment = snapshot.environment();
        acceptedUnderground = snapshot.underground();
        acceptedActivity = snapshot.activity();
        acceptedDimension = snapshot.dimension();
        acceptedTimeOfDay = snapshot.timeOfDay();
        acceptedWeather = snapshot.weather();
        biomeCandidate = null;
        undergroundCandidate = null;
        activityCandidate = null;
        inCombat = false;
        combatMusicReady = false;
        combatHoldActive = false;
        nearBoss = false;
        engagementTimers.clear();
        structureTriggersEnabled = snapshot.structureDataAvailable();
        structureDataMissingLogged = false;
        structureDataRecoveredLogged = false;
        structureDataWasMissing = !snapshot.structureDataAvailable();
        structureKeys.clear();
        biomeLastSettledElapsed.clear();
        sessionClock.reset();
        combatQuietTimer.reset();
        bossHoldTimer.reset();
        bossQuietTimer.reset();
        rememberSettledBiome();
        rememberStructuresWithoutTrigger(snapshot);
        if (!structureTriggersEnabled) {
            logMissingStructureData();
        }
    }

    private void adoptDimensionBaseline(ContextSnapshot snapshot, List<StabilizedTrigger> triggers) {
        acceptedDimension = snapshot.dimension();
        acceptedBiome = snapshot.biomeId();
        acceptedEnvironment = snapshot.environment();
        acceptedUnderground = snapshot.underground();
        acceptedActivity = snapshot.activity();
        acceptedTimeOfDay = snapshot.timeOfDay();
        acceptedWeather = snapshot.weather();
        biomeCandidate = null;
        undergroundCandidate = null;
        activityCandidate = null;
        settled = snapshot;
        triggers.add(StabilizedTrigger.DIMENSION_CHANGE);
        rememberSettledBiome();
        rememberStructuresWithoutTrigger(snapshot);
    }

    private void settleImmediateFields(ContextSnapshot snapshot) {
        acceptedTimeOfDay = snapshot.timeOfDay();
        acceptedWeather = snapshot.weather();
    }

    private void updateBiome(ContextSnapshot snapshot, boolean paused, List<StabilizedTrigger> triggers) {
        String observed = snapshot.biomeId();
        if (observed.equals(acceptedBiome)) {
            biomeCandidate = null;
            return;
        }
        if (biomeCandidate == null || !observed.equals(biomeCandidate.value)) {
            biomeCandidate = new DwellCandidate(observed, drawBiomeDwell(observed), clock);
        }
        boolean frozen = paused || snapshot.elytraFlying();
        biomeCandidate.timer.tick(frozen);
        if (!frozen && biomeCandidate.timer.hasReached(biomeCandidate.dwellMillis)) {
            acceptedBiome = observed;
            biomeCandidate = null;
            triggers.add(StabilizedTrigger.BIOME_CHANGE);
        }
    }

    private void updateUnderground(
            ContextSnapshot snapshot, boolean paused, List<StabilizedTrigger> triggers) {
        String observed = snapshot.environment();
        if (observed.equals(acceptedEnvironment)) {
            undergroundCandidate = null;
            return;
        }
        if (undergroundCandidate == null || !observed.equals(undergroundCandidate.value)) {
            undergroundCandidate = new DwellCandidate(
                    observed,
                    UNDERGROUND_DWELL_MILLIS,
                    clock);
        }
        undergroundCandidate.timer.tick(paused);
        if (!paused && undergroundCandidate.timer.hasReached(undergroundCandidate.dwellMillis)) {
            acceptedEnvironment = observed;
            acceptedUnderground = snapshot.underground();
            undergroundCandidate = null;
            triggers.add(StabilizedTrigger.UNDERGROUND_CHANGE);
        }
    }

    private void updateActivity(
            ContextSnapshot snapshot, boolean paused, List<StabilizedTrigger> triggers) {
        String observed = snapshot.activity();
        if (observed.equals(acceptedActivity)) {
            activityCandidate = null;
            return;
        }
        if (activityCandidate == null || !observed.equals(activityCandidate.value)) {
            activityCandidate = new DwellCandidate(
                    observed,
                    drawInclusive(ACTIVITY_DWELL_MIN_MILLIS, ACTIVITY_DWELL_MAX_MILLIS),
                    clock);
        }
        activityCandidate.timer.tick(paused);
        if (!paused && activityCandidate.timer.hasReached(activityCandidate.dwellMillis)) {
            acceptedActivity = observed;
            activityCandidate = null;
            triggers.add(StabilizedTrigger.ACTIVITY_CHANGE);
        }
    }

    private void updateCombat(
            ContextSnapshot snapshot, boolean paused, List<StabilizedTrigger> triggers) {
        boolean countingAggro = snapshot.countingAggroPresent();
        boolean combatDamagedRecently = snapshot.combatDamageWithin(
                clock.millis(), COMBAT_DAMAGE_WINDOW_MILLIS);
        boolean suppressed = combatSuppressed(snapshot);

        if (suppressed) {
            engagementTimers.clear();
        } else {
            updateEngagementTimers(snapshot, paused);
        }

        if (!inCombat) {
            boolean holdResume = combatHoldActive && combatDamagedRecently;
            boolean reengaged = countingAggro || holdResume;
            if (!paused && reengaged && !suppressed) {
                inCombat = true;
                combatQuietTimer.reset();
                triggers.add(StabilizedTrigger.COMBAT_START);
                LOGGER.debug("inCombat flipped true");
                if (combatHoldActive) {
                    // Cancel during the hold resumes the fight already in progress.
                    combatMusicReady = true;
                } else {
                    maybeReadyCombatMusic(snapshot);
                }
            }
            return;
        }

        maybeReadyCombatMusic(snapshot);

        boolean quiet = !combatDamagedRecently && !countingAggro;
        if (quiet) {
            combatQuietTimer.tick(paused);
            if (!paused && combatQuietTimer.hasReached(COMBAT_EXIT_QUIET_MILLIS)) {
                inCombat = false;
                combatMusicReady = false;
                engagementTimers.clear();
                triggers.add(StabilizedTrigger.COMBAT_END);
                LOGGER.debug("inCombat flipped false");
            }
        } else {
            combatQuietTimer.reset();
            combatQuietTimer.tick(paused);
        }
    }

    private void updateEngagementTimers(ContextSnapshot snapshot, boolean paused) {
        List<CombatThreatMob> counting = snapshot.resolvedCombatThreatMobs();
        Map<Integer, Boolean> seen = new HashMap<>();
        for (CombatThreatMob mob : counting) {
            if (mob == null) {
                continue;
            }
            seen.put(mob.entityId(), Boolean.TRUE);
            PauseAwareTimer timer = engagementTimers.get(mob.entityId());
            if (timer == null) {
                timer = new PauseAwareTimer(clock);
                engagementTimers.put(mob.entityId(), timer);
            } else {
                timer.tick(paused);
            }
        }
        engagementTimers.keySet().removeIf(id -> !seen.containsKey(id));
    }

    private void maybeReadyCombatMusic(ContextSnapshot snapshot) {
        if (combatMusicReady || !inCombat) {
            return;
        }
        if (CombatThreatThreshold.met(
                combatIntensity,
                snapshot.resolvedCombatThreatMobs(),
                engagementSnapshot(),
                snapshot.recentMobDamageHp())) {
            combatMusicReady = true;
            LOGGER.debug("Combat music threat threshold met");
        }
    }

    private Map<Integer, Long> engagementSnapshot() {
        Map<Integer, Long> elapsed = new HashMap<>();
        for (Map.Entry<Integer, PauseAwareTimer> entry : engagementTimers.entrySet()) {
            elapsed.put(entry.getKey(), entry.getValue().elapsedMillis());
        }
        return elapsed;
    }

    private static boolean combatSuppressed(ContextSnapshot snapshot) {
        return "spectator".equals(snapshot.activity()) || playerDead(snapshot);
    }

    static boolean playerDead(ContextSnapshot snapshot) {
        if (snapshot.health() <= 0.0f) {
            return true;
        }
        String activity = snapshot.activity();
        return "dead".equals(activity) || "dying".equals(activity);
    }

    private void updateBoss(
            ContextSnapshot snapshot, boolean paused, List<StabilizedTrigger> triggers) {
        boolean signal = snapshot.bossSignalPresent();
        if (signal) {
            bossHoldTimer.tick(paused);
            bossQuietTimer.reset();
            bossQuietTimer.tick(paused);
        } else {
            bossHoldTimer.reset();
            bossHoldTimer.tick(paused);
        }

        if (!nearBoss) {
            if (!paused && signal && bossHoldTimer.hasReached(BOSS_HOLD_MILLIS)) {
                nearBoss = true;
                bossQuietTimer.reset();
                triggers.add(StabilizedTrigger.BOSS_START);
            }
            return;
        }

        if (!signal) {
            bossQuietTimer.tick(paused);
            if (!paused && bossQuietTimer.hasReached(BOSS_EXIT_QUIET_MILLIS)) {
                nearBoss = false;
                triggers.add(StabilizedTrigger.BOSS_END);
            }
        }
    }

    private void updateStructures(ContextSnapshot snapshot, List<StabilizedTrigger> triggers) {
        if (!snapshot.structureDataAvailable()) {
            structureTriggersEnabled = false;
            structureDataWasMissing = true;
            logMissingStructureData();
            return;
        }
        if (structureDataWasMissing) {
            structureDataWasMissing = false;
            logRecoveredStructureData();
        }
        structureTriggersEnabled = true;
        for (StructureSighting sighting : snapshot.structures()) {
            String key = sighting.locationKey();
            if (structureKeys.containsKey(key)) {
                structureKeys.put(key, Boolean.TRUE);
                continue;
            }
            rememberStructureKey(key);
            triggers.add(StabilizedTrigger.STRUCTURE_DISCOVERY);
        }
    }

    private void rememberStructuresWithoutTrigger(ContextSnapshot snapshot) {
        if (!snapshot.structureDataAvailable()) {
            return;
        }
        for (StructureSighting sighting : snapshot.structures()) {
            rememberStructureKey(sighting.locationKey());
        }
    }

    private void rememberStructureKey(String key) {
        structureKeys.put(key, Boolean.TRUE);
        if (structureKeys.size() > STRUCTURE_LRU_CAPACITY) {
            Iterator<String> eldest = structureKeys.keySet().iterator();
            if (eldest.hasNext()) {
                eldest.next();
                eldest.remove();
            }
        }
    }

    private void commitSettledIfObservationMatches() {
        if (observationMatchesAccepted(lastObserved)) {
            settled = lastObserved;
        }
    }

    private boolean observationMatchesAccepted(ContextSnapshot snapshot) {
        return snapshot.dimension().equals(acceptedDimension)
                && snapshot.biomeId().equals(acceptedBiome)
                && snapshot.environment().equals(acceptedEnvironment)
                && snapshot.underground() == acceptedUnderground
                && snapshot.activity().equals(acceptedActivity)
                && snapshot.timeOfDay().equals(acceptedTimeOfDay)
                && snapshot.weather().equals(acceptedWeather);
    }

    private void rememberSettledBiome() {
        biomeLastSettledElapsed.put(acceptedBiome, sessionClock.elapsedMillis());
    }

    private long drawBiomeDwell(String candidateBiome) {
        Long lastSettled = biomeLastSettledElapsed.get(candidateBiome);
        boolean recentlyVisited = lastSettled != null
                && sessionClock.elapsedMillis() - lastSettled <= RECENT_BIOME_WINDOW_MILLIS;
        if (recentlyVisited) {
            return drawInclusive(BIOME_RECENT_DWELL_MIN_MILLIS, BIOME_RECENT_DWELL_MAX_MILLIS);
        }
        return drawInclusive(BIOME_DWELL_MIN_MILLIS, BIOME_DWELL_MAX_MILLIS);
    }

    private long drawInclusive(long minMillis, long maxMillis) {
        int span = (int) (maxMillis - minMillis);
        return minMillis + random.nextInt(span + 1);
    }

    private void logMissingStructureData() {
        if (structureDataMissingLogged) {
            return;
        }
        structureDataMissingLogged = true;
        LOGGER.debug("Structure data is unavailable; structure triggers paused until data arrives");
    }

    private void logRecoveredStructureData() {
        if (structureDataRecoveredLogged) {
            return;
        }
        structureDataRecoveredLogged = true;
        LOGGER.debug("Structure data recovered; structure triggers resumed");
    }

    private StabilizerTick result(List<StabilizedTrigger> triggers) {
        return new StabilizerTick(
                settled, triggers, inCombat, nearBoss, structureTriggersEnabled, combatMusicReady);
    }

    private static final class DwellCandidate {
        private final String value;
        private final long dwellMillis;
        private final PauseAwareTimer timer;

        private DwellCandidate(String value, long dwellMillis, Clock clock) {
            this.value = value;
            this.dwellMillis = dwellMillis;
            this.timer = new PauseAwareTimer(clock);
        }
    }
}
