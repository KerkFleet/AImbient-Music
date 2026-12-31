package com.kerkfleet.aimbientmusic.client.gather;

import java.util.List;

/**
 * Counting snapshot after one gather. Combat state changes stay outside this
 * result.
 *
 * @param countingMobs           engaged mobs
 * @param mobCount               mobs that count toward the mob-count threshold
 * @param timersSuppressed       creative, spectator, or peaceful
 */
public record AggroCountingResult(
        List<CountingAggroMob> countingMobs,
        int mobCount,
        boolean timersSuppressed) {

    /**
     * Copies the counting list so callers cannot mutate stored state.
     */
    public AggroCountingResult {
        countingMobs = countingMobs == null ? List.of() : List.copyOf(countingMobs);
        if (mobCount < 0) {
            mobCount = 0;
        }
    }

    /**
     * Empty result used when counting is suppressed or no mobs count.
     *
     * @param timersSuppressed true when timers must not accumulate
     * @return empty result
     */
    public static AggroCountingResult empty(boolean timersSuppressed) {
        return new AggroCountingResult(List.of(), 0, timersSuppressed);
    }

    /**
     * Counting mobs for this gather.
     *
     * @return immutable counting list
     */
    @Override
    public List<CountingAggroMob> countingMobs() {
        return List.copyOf(countingMobs);
    }
}
