package com.kerkfleet.aimbientmusic.client.gather;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Applies aggro, vanilla-table, neutral, split-slime, and damage-traded
 * counting rules. Holds and engagement timers use the injected gather clock.
 */
public final class AggroCounting {

    /** Generic aggressive-flag hold. */
    public static final long FLAG_HOLD_MILLIS = 2_000L;

    /** Recent hit that keeps an aggro mob counting without line of sight. */
    public static final long HIT_WINDOW_MILLIS = 3_000L;

    private final Map<Integer, Long> lastFlagOnAt = new HashMap<>();
    private final Map<Integer, Long> lastTableSignalAt = new HashMap<>();
    private final Map<Integer, Long> engagedSince = new HashMap<>();
    private final Set<Integer> seenAggressive = new HashSet<>();

    /**
     * Counts engaged mobs for one gather.
     *
     * @param nowMillis                 gather clock
     * @param samples                   scanned and damage-attributed mobs
     * @param memory                    per-entity damage memory
     * @param timersSuppressed          creative, spectator, or peaceful
     * @param splitChildrenAwaitingHit  split children that have not traded damage
     * @return counting result
     */
    public AggroCountingResult evaluate(
            long nowMillis,
            List<AggroMobSample> samples,
            ClientCombatMemory memory,
            boolean timersSuppressed,
            Set<Integer> splitChildrenAwaitingHit) {
        if (timersSuppressed) {
            resetTimers();
            return AggroCountingResult.empty(true);
        }
        ClientCombatMemory combat = memory == null ? new ClientCombatMemory() : memory;
        Set<Integer> splitWaiting = splitChildrenAwaitingHit == null
                ? Set.of()
                : splitChildrenAwaitingHit;
        Set<Integer> seen = new HashSet<>();
        List<CountingAggroMob> counting = new ArrayList<>();
        int mobCount = 0;
        if (samples != null) {
            for (AggroMobSample sample : samples) {
                if (sample == null) {
                    continue;
                }
                seen.add(sample.entityId());
                observeSignals(nowMillis, sample);
                if (!counts(nowMillis, sample, combat)) {
                    engagedSince.remove(sample.entityId());
                    continue;
                }
                long started = engagedSince.computeIfAbsent(sample.entityId(), id -> nowMillis);
                long engagement = Math.max(0L, nowMillis - started);
                boolean towardCount = !splitWaiting.contains(sample.entityId());
                counting.add(new CountingAggroMob(
                        sample.entityId(),
                        sample.entityTypeId(),
                        towardCount,
                        engagement,
                        sample.tough()));
                if (towardCount) {
                    mobCount++;
                }
            }
        }
        dropMissing(seen);
        return new AggroCountingResult(List.copyOf(counting), mobCount, false);
    }

    /**
     * Clears holds and engagement timers.
     */
    public void reset() {
        lastFlagOnAt.clear();
        lastTableSignalAt.clear();
        engagedSince.clear();
        seenAggressive.clear();
    }

    private void resetTimers() {
        engagedSince.clear();
    }

    private void observeSignals(long nowMillis, AggroMobSample sample) {
        if (!sample.alive()) {
            lastFlagOnAt.remove(sample.entityId());
            lastTableSignalAt.remove(sample.entityId());
            return;
        }
        if (sample.aggressive()) {
            lastFlagOnAt.put(sample.entityId(), nowMillis);
            seenAggressive.add(sample.entityId());
        }
        if (tableSignalActive(sample)) {
            lastTableSignalAt.put(sample.entityId(), nowMillis);
        }
    }

    private boolean counts(long nowMillis, AggroMobSample sample, ClientCombatMemory memory) {
        if (!sample.alive() || sample.fightingForPlayer()) {
            return false;
        }
        if (sample.neutral() || NeutralMobTable.isNeutral(sample.entityTypeId())) {
            return damageWithin(nowMillis, sample, memory, 5_000L);
        }
        VanillaAggroTable.Signal signal = VanillaAggroTable.signalFor(sample.entityTypeId());
        if (signal == VanillaAggroTable.Signal.DAMAGE_TRADED) {
            return damageWithin(
                    nowMillis,
                    sample,
                    memory,
                    VanillaAggroTable.damageWindowMillis(sample.entityTypeId()));
        }
        if (signal == VanillaAggroTable.Signal.PILLAGER) {
            if (flagHeld(nowMillis, sample.entityId()) || sample.aggressive()) {
                return engaged(nowMillis, sample, memory);
            }
            return damageWithin(nowMillis, sample, memory, 5_000L);
        }
        if (signal == VanillaAggroTable.Signal.SHULKER_PEEK) {
            return sample.shulkerPeek() == 100 && engaged(nowMillis, sample, memory);
        }
        if (signal == VanillaAggroTable.Signal.GHAST_CHARGE
                && hitWithin(nowMillis, sample.entityId(), memory)) {
            return true;
        }
        if (signal != VanillaAggroTable.Signal.FLAG
                && signal != VanillaAggroTable.Signal.CREEPER_SWELL
                && signal != VanillaAggroTable.Signal.ENDERMAN_ANGER) {
            return tableHeld(nowMillis, sample, signal) && engaged(nowMillis, sample, memory);
        }
        if (signal == VanillaAggroTable.Signal.CREEPER_SWELL) {
            return sample.creeperSwelling() && engaged(nowMillis, sample, memory);
        }
        if (signal == VanillaAggroTable.Signal.ENDERMAN_ANGER) {
            return sample.endermanCreepy() && engaged(nowMillis, sample, memory);
        }
        if (flagHeld(nowMillis, sample.entityId()) || sample.aggressive()) {
            return engaged(nowMillis, sample, memory);
        }
        if (!VanillaAggroTable.vanilla(sample.entityTypeId())
                && sample.enemy()
                && !seenAggressive.contains(sample.entityId())) {
            return damageWithin(nowMillis, sample, memory, 5_000L);
        }
        return false;
    }

    private boolean tableHeld(
            long nowMillis, AggroMobSample sample, VanillaAggroTable.Signal signal) {
        if (tableSignalActive(sample)) {
            return true;
        }
        Long last = lastTableSignalAt.get(sample.entityId());
        if (last == null) {
            return false;
        }
        long hold = VanillaAggroTable.holdMillis(signal);
        return hold > 0L && nowMillis - last <= hold;
    }

    private static boolean tableSignalActive(AggroMobSample sample) {
        VanillaAggroTable.Signal signal = VanillaAggroTable.signalFor(sample.entityTypeId());
        return switch (signal) {
            case GHAST_CHARGE -> sample.ghastCharging();
            case BLAZE_CHARGE -> sample.blazeCharged();
            case GUARDIAN_BEAM -> sample.guardianBeamOnPlayer();
            case VEX_CHARGE -> sample.vexCharging();
            default -> false;
        };
    }

    private boolean flagHeld(long nowMillis, int entityId) {
        Long last = lastFlagOnAt.get(entityId);
        return last != null && nowMillis - last <= FLAG_HOLD_MILLIS;
    }

    private static boolean engaged(
            long nowMillis, AggroMobSample sample, ClientCombatMemory memory) {
        if (sample.lineOfSight()) {
            return true;
        }
        return hitWithin(nowMillis, sample.entityId(), memory);
    }

    private static boolean hitWithin(long nowMillis, int entityId, ClientCombatMemory memory) {
        long age = memory.millisSinceHitPlayer(entityId, nowMillis);
        return age >= 0L && age <= HIT_WINDOW_MILLIS;
    }

    private static boolean damageWithin(
            long nowMillis, AggroMobSample sample, ClientCombatMemory memory, long window) {
        long age = memory.millisSinceDamageTraded(sample.entityId(), nowMillis);
        return age >= 0L && age <= window;
    }

    private void dropMissing(Set<Integer> seen) {
        lastFlagOnAt.keySet().retainAll(seen);
        lastTableSignalAt.keySet().retainAll(seen);
        engagedSince.keySet().retainAll(seen);
        seenAggressive.retainAll(seen);
    }
}
