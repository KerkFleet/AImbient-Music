package com.kerkfleet.aimbientmusic.client.gather;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Sustained sneaking plus sliding-window building and mining.
 *
 * <p>Sneak uses two timestamps: crouch start and release. Building and mining
 * keep event times inside a 15 s window and stay active for 10 s after the
 * last counted action. Call {@link #reset()} on session end.
 */
public final class ActivityDetector {

    /** Continuous Shift hold required before {@code sneaking} starts. */
    public static final long SNEAK_HOLD_MS = 5_000L;

    /** Sticky {@code sneaking} window after Shift is released. */
    public static final long SNEAK_RELEASE_MS = 5_000L;

    /** Sliding window for placement and break counts. */
    public static final long WINDOW_MS = 15_000L;

    /** How long building or mining stays active after the last action. */
    public static final long LINGER_MS = 10_000L;

    /** Placements or breaks inside {@link #WINDOW_MS} that start the label. */
    public static final int ACTION_THRESHOLD = 5;

    /** Continuous breaking that counts as mining without five breaks. */
    public static final long SUSTAINED_BREAK_MS = 6_000L;

    private static final long UNSET = Long.MIN_VALUE;

    private final LongSupplier clock;
    private final Deque<Long> placements = new ArrayDeque<>();
    private final Deque<Long> breaks = new ArrayDeque<>();

    private long crouchStartMs = UNSET;
    private long releaseMs = UNSET;
    private long lastPlacementMs = UNSET;
    private long lastMiningActivityMs = UNSET;
    private long breakHoldStartMs = UNSET;

    /**
     * Creates a detector that reads {@link System#currentTimeMillis()}.
     */
    public ActivityDetector() {
        this(System::currentTimeMillis);
    }

    /**
     * Creates a detector with an injectable clock.
     *
     * @param clock millisecond clock
     */
    public ActivityDetector(LongSupplier clock) {
        this.clock = Objects.requireNonNull(clock, "clock cannot be null");
    }

    /**
     * Samples whether Shift is currently held.
     *
     * @param shiftDown true when {@code isShiftKeyDown} is true
     */
    public void observeSneak(boolean shiftDown) {
        observeSneak(shiftDown, clock.getAsLong());
    }

    /**
     * Records one confirmed block placement.
     */
    public void recordPlacement() {
        recordPlacement(clock.getAsLong());
    }

    /**
     * Records one confirmed block break.
     */
    public void recordBreak() {
        recordBreak(clock.getAsLong());
    }

    /**
     * Samples whether the player is actively breaking a block.
     *
     * @param breaking true while a pickaxe or shovel is mining
     */
    public void observeBreaking(boolean breaking) {
        observeBreaking(breaking, clock.getAsLong());
    }

    /**
     * True when sustained sneaking is active, including the release cooldown.
     *
     * @return true when the snapshot should emit {@code sneaking}
     */
    public boolean sneaking() {
        return sneaking(clock.getAsLong());
    }

    /**
     * True when recent placements keep {@code building} active.
     *
     * @return true when the snapshot should emit {@code building}
     */
    public boolean building() {
        return building(clock.getAsLong());
    }

    /**
     * True when recent breaks or sustained breaking keep {@code mining} active.
     *
     * @return true when the snapshot should emit {@code mining}
     */
    public boolean mining() {
        return mining(clock.getAsLong());
    }

    /**
     * Clears sneak timestamps and building/mining counters.
     */
    public void reset() {
        crouchStartMs = UNSET;
        releaseMs = UNSET;
        lastPlacementMs = UNSET;
        lastMiningActivityMs = UNSET;
        breakHoldStartMs = UNSET;
        placements.clear();
        breaks.clear();
    }

    void observeSneak(boolean shiftDown, long now) {
        if (shiftDown) {
            if (crouchStartMs == UNSET || sneakCleared(now)) {
                crouchStartMs = now;
            }
            releaseMs = UNSET;
            return;
        }
        if (crouchStartMs == UNSET) {
            return;
        }
        if (!sneakHoldReached(releaseMs == UNSET ? now : releaseMs)) {
            crouchStartMs = UNSET;
            releaseMs = UNSET;
            return;
        }
        if (releaseMs == UNSET) {
            releaseMs = now;
        }
        if (now - releaseMs >= SNEAK_RELEASE_MS) {
            crouchStartMs = UNSET;
            releaseMs = UNSET;
        }
    }

    void recordPlacement(long now) {
        prune(placements, now);
        placements.addLast(now);
        lastPlacementMs = now;
    }

    void recordBreak(long now) {
        prune(breaks, now);
        breaks.addLast(now);
        lastMiningActivityMs = now;
    }

    void observeBreaking(boolean breaking, long now) {
        if (breaking) {
            if (breakHoldStartMs == UNSET) {
                breakHoldStartMs = now;
            }
            lastMiningActivityMs = now;
            return;
        }
        breakHoldStartMs = UNSET;
    }

    boolean sneaking(long now) {
        if (crouchStartMs == UNSET) {
            return false;
        }
        if (releaseMs != UNSET && now - releaseMs >= SNEAK_RELEASE_MS) {
            return false;
        }
        long heldUntil = releaseMs == UNSET ? now : releaseMs;
        return sneakHoldReached(heldUntil);
    }

    boolean building(long now) {
        prune(placements, now);
        if (placements.size() < ACTION_THRESHOLD || lastPlacementMs == UNSET) {
            return false;
        }
        return now - lastPlacementMs <= LINGER_MS;
    }

    boolean mining(long now) {
        prune(breaks, now);
        boolean counted = breaks.size() >= ACTION_THRESHOLD;
        boolean sustained = breakHoldStartMs != UNSET && now - breakHoldStartMs >= SUSTAINED_BREAK_MS;
        if (!counted && !sustained) {
            return false;
        }
        if (lastMiningActivityMs == UNSET) {
            return sustained;
        }
        return now - lastMiningActivityMs <= LINGER_MS || sustained;
    }

    private boolean sneakHoldReached(long heldUntil) {
        return crouchStartMs != UNSET && heldUntil - crouchStartMs >= SNEAK_HOLD_MS;
    }

    private boolean sneakCleared(long now) {
        return releaseMs != UNSET && now - releaseMs >= SNEAK_RELEASE_MS;
    }

    private static void prune(Deque<Long> times, long now) {
        while (!times.isEmpty() && now - times.peekFirst() > WINDOW_MS) {
            times.removeFirst();
        }
    }
}
