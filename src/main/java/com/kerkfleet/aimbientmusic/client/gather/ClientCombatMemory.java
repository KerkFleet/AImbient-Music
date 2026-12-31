package com.kerkfleet.aimbientmusic.client.gather;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Client-side combat damage memory.
 *
 * Forge 1.20.1 does not apply {@code LocalPlayer.hurt} on the client, so
 * {@code getLastHurtByMobTimestamp} and {@code getLastHurtMobTimestamp} stay
 * unset during real survival combat. Health drops, the client's last damage
 * source, and nearby hostile health drops are latched here instead.
 */
public final class ClientCombatMemory {

    /** Mob-damage window used by the combat-music HP row. */
    public static final long MOB_DAMAGE_WINDOW_MILLIS = 5_000L;

    private float lastHealth = Float.NaN;
    private long lastDamageTakenAtMillis = -1L;
    private long lastDamageDealtAtMillis = -1L;
    private long lastCombatDamageAtMillis = -1L;
    private final Map<Integer, Float> hostileHealth = new HashMap<>();
    private final Map<Integer, Long> damageTradedAt = new HashMap<>();
    private final Map<Integer, Long> hitPlayerAt = new HashMap<>();
    private final List<MobDamageSample> mobDamageSamples = new ArrayList<>();

    /**
     * Records player health, the client last-damage source, and any hurt
     * timestamps that did update.
     *
     * @param nowMillis              current clock millis
     * @param health                 current player health
     * @param recentDamageSource     true when {@code getLastDamageSource} is set
     * @param hurtByMobTimestamp     {@code getLastHurtByMobTimestamp}, or 0
     * @param hurtMobTimestamp       {@code getLastHurtMobTimestamp}, or 0
     * @param tickCount              player {@code tickCount}
     */
    public void observePlayer(
            long nowMillis,
            float health,
            boolean recentDamageSource,
            int hurtByMobTimestamp,
            int hurtMobTimestamp,
            int tickCount) {
        observePlayer(
                nowMillis,
                health,
                recentDamageSource,
                hurtByMobTimestamp,
                hurtMobTimestamp,
                tickCount,
                false);
    }

    /**
     * Records player health and, when the hit came from a mob, the HP lost.
     *
     * @param nowMillis              current clock millis
     * @param health                 current player health
     * @param recentDamageSource     true when {@code getLastDamageSource} is set
     * @param hurtByMobTimestamp     {@code getLastHurtByMobTimestamp}, or 0
     * @param hurtMobTimestamp       {@code getLastHurtMobTimestamp}, or 0
     * @param tickCount              player {@code tickCount}
     * @param mobDamage              true when the last damage source is a mob
     */
    public void observePlayer(
            long nowMillis,
            float health,
            boolean recentDamageSource,
            int hurtByMobTimestamp,
            int hurtMobTimestamp,
            int tickCount,
            boolean mobDamage) {
        if (!Float.isNaN(lastHealth) && health + 0.001f < lastHealth) {
            lastDamageTakenAtMillis = nowMillis;
            if (mobDamage) {
                mobDamageSamples.add(new MobDamageSample(nowMillis, lastHealth - health));
            }
        }
        lastHealth = health;
        if (recentDamageSource) {
            lastDamageTakenAtMillis = nowMillis;
        }
        latchTickAge(nowMillis, hurtByMobTimestamp, tickCount, true);
        latchTickAge(nowMillis, hurtMobTimestamp, tickCount, false);
    }

    /**
     * Records one nearby hostile health sample. A drop counts as damage dealt.
     *
     * @param nowMillis current clock millis
     * @param entityId  client entity id
     * @param health    current hostile health
     * @param seenIds   ids observed on this scan; may be null
     */
    public void observeHostile(long nowMillis, int entityId, float health, Set<Integer> seenIds) {
        if (seenIds != null) {
            seenIds.add(entityId);
        }
        Float previous = hostileHealth.put(entityId, health);
        if (previous != null && health + 0.001f < previous) {
            lastDamageDealtAtMillis = nowMillis;
            damageTradedAt.put(entityId, nowMillis);
        }
    }

    /**
     * Records damage traded with one mob, including a hit on the player.
     *
     * @param nowMillis current clock millis
     * @param entityId  client entity id
     * @param hitPlayer true when that mob hit the player
     */
    public void observeDamageTraded(long nowMillis, int entityId, boolean hitPlayer) {
        if (entityId < 0) {
            return;
        }
        damageTradedAt.put(entityId, nowMillis);
        if (hitPlayer) {
            hitPlayerAt.put(entityId, nowMillis);
            lastDamageTakenAtMillis = nowMillis;
        } else {
            lastDamageDealtAtMillis = nowMillis;
        }
    }

    /**
     * Milliseconds since damage was traded with one mob.
     *
     * @param entityId  client entity id
     * @param nowMillis current clock millis
     * @return age in milliseconds, or {@code -1} when none
     */
    public long millisSinceDamageTraded(int entityId, long nowMillis) {
        Long stamped = damageTradedAt.get(entityId);
        return stamped == null ? -1L : age(stamped, nowMillis);
    }

    /**
     * Milliseconds since one mob last hit the player.
     *
     * @param entityId  client entity id
     * @param nowMillis current clock millis
     * @return age in milliseconds, or {@code -1} when none
     */
    public long millisSinceHitPlayer(int entityId, long nowMillis) {
        Long stamped = hitPlayerAt.get(entityId);
        return stamped == null ? -1L : age(stamped, nowMillis);
    }

    /**
     * Drops hostile health samples that were not seen on this scan.
     *
     * @param seenIds ids observed on this scan
     */
    public void retainHostiles(Set<Integer> seenIds) {
        if (seenIds == null || seenIds.isEmpty()) {
            hostileHealth.clear();
            return;
        }
        hostileHealth.keySet().retainAll(seenIds);
    }

    /**
     * Milliseconds since the last observed damage taken.
     *
     * @param nowMillis current clock millis
     * @return age in milliseconds, or {@code -1} when none
     */
    public long millisSinceDamageTaken(long nowMillis) {
        return age(lastDamageTakenAtMillis, nowMillis);
    }

    /**
     * Milliseconds since the last observed damage dealt.
     *
     * @param nowMillis current clock millis
     * @return age in milliseconds, or {@code -1} when none
     */
    public long millisSinceDamageDealt(long nowMillis) {
        return age(lastDamageDealtAtMillis, nowMillis);
    }

    /**
     * Hit points of mob damage taken within the last 5 s.
     *
     * @param nowMillis current clock millis
     * @return summed HP, or {@code 0} when none
     */
    public float recentMobDamageHp(long nowMillis) {
        pruneMobDamage(nowMillis);
        float total = 0.0f;
        for (MobDamageSample sample : mobDamageSamples) {
            total += sample.hp;
        }
        return total;
    }

    /**
     * Records cancel-eligible combat damage.
     *
     * @param nowMillis current clock millis
     */
    public void observeCombatDamage(long nowMillis) {
        lastCombatDamageAtMillis = nowMillis;
    }

    /**
     * Milliseconds since the last cancel-eligible combat damage trade.
     *
     * @param nowMillis current clock millis
     * @return age in milliseconds, or {@code -1} when none
     */
    public long millisSinceCombatDamage(long nowMillis) {
        return age(lastCombatDamageAtMillis, nowMillis);
    }

    /**
     * Clears latched combat samples. Call on logout, world leave, or death.
     */
    public void reset() {
        lastHealth = Float.NaN;
        lastDamageTakenAtMillis = -1L;
        lastDamageDealtAtMillis = -1L;
        lastCombatDamageAtMillis = -1L;
        hostileHealth.clear();
        damageTradedAt.clear();
        hitPlayerAt.clear();
        mobDamageSamples.clear();
    }

    private void pruneMobDamage(long nowMillis) {
        Iterator<MobDamageSample> iterator = mobDamageSamples.iterator();
        while (iterator.hasNext()) {
            MobDamageSample sample = iterator.next();
            long age = nowMillis - sample.atMillis;
            if (age < 0L || age > MOB_DAMAGE_WINDOW_MILLIS) {
                iterator.remove();
            }
        }
    }

    private record MobDamageSample(long atMillis, float hp) {
    }

    /**
     * Empty seen-id set for one gather scan.
     *
     * @return a new mutable set
     */
    public static Set<Integer> newSeenIds() {
        return new HashSet<>();
    }

    private void latchTickAge(long nowMillis, int eventTick, int currentTick, boolean taken) {
        long age = EntityTickTimes.millisSince(eventTick, currentTick);
        if (age < 0L) {
            return;
        }
        long stamped = nowMillis - age;
        if (taken) {
            if (lastDamageTakenAtMillis < 0L || stamped > lastDamageTakenAtMillis) {
                lastDamageTakenAtMillis = stamped;
            }
            return;
        }
        if (lastDamageDealtAtMillis < 0L || stamped > lastDamageDealtAtMillis) {
            lastDamageDealtAtMillis = stamped;
        }
    }

    private static long age(long stampedAtMillis, long nowMillis) {
        if (stampedAtMillis < 0L) {
            return -1L;
        }
        long elapsed = nowMillis - stampedAtMillis;
        return elapsed < 0L ? -1L : elapsed;
    }
}
