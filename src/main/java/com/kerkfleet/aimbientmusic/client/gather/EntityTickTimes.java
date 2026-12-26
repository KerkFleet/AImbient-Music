package com.kerkfleet.aimbientmusic.client.gather;

/**
 * Converts entity tick counts into milliseconds.
 * {@code getLastHurtByMobTimestamp} and {@code getLastHurtMobTimestamp} store
 * {@code entity.tickCount}, not {@code System.currentTimeMillis()}.
 */
public final class EntityTickTimes {

    public static final long MILLIS_PER_TICK = 50L;

    private EntityTickTimes() {
    }

    /**
     * @param eventTick   entity tick when the hit happened; {@code 0} means it never happened
     * @param currentTick the entity's current {@code tickCount}
     * @return milliseconds since the hit, or {@code -1} when there was no hit
     */
    public static long millisSince(int eventTick, int currentTick) {
        if (eventTick <= 0 || currentTick < 0) {
            return -1L;
        }
        long elapsedTicks = (long) currentTick - eventTick;
        if (elapsedTicks < 0L) {
            return -1L;
        }
        return elapsedTicks * MILLIS_PER_TICK;
    }

    /**
     * Converts a relative "millis since hit" into an absolute clock timestamp.
     *
     * @param nowMillis   current clock millis
     * @param millisSince milliseconds since the hit, or negative when none
     * @return absolute timestamp, or {@code -1} when there was no hit
     */
    public static long absoluteTimestamp(long nowMillis, long millisSince) {
        if (millisSince < 0L) {
            return -1L;
        }
        return nowMillis - millisSince;
    }
}
