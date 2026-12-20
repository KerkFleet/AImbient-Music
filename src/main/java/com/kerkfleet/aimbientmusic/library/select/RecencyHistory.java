package com.kerkfleet.aimbientmusic.library.select;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

/**
 * In-memory last-played order used by {@link TrackSelector}.
 *
 * The newest play is at the end. History is capped at the recency-penalty
 * window so selection never writes disk.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class RecencyHistory {

    /** Plays older than this no longer receive a recency penalty. */
    public static final int PENALTY_WINDOW = 20;

    private final Deque<String> plays = new ArrayDeque<>();

    /**
     * Records {@code trackId} as the most recently played track.
     *
     * @param trackId played track id
     */
    public synchronized void record(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return;
        }
        plays.addLast(trackId);
        while (plays.size() > PENALTY_WINDOW) {
            plays.removeFirst();
        }
    }

    /**
     * Returns how many plays ago {@code trackId} last appeared.
     *
     * @param trackId track id
     * @return 1 when it was the most recent play, or 0 when it is absent
     */
    public synchronized int playsAgo(String trackId) {
        if (trackId == null || trackId.isBlank() || plays.isEmpty()) {
            return 0;
        }
        int ago = 0;
        var iterator = plays.descendingIterator();
        while (iterator.hasNext()) {
            ago++;
            if (trackId.equals(iterator.next())) {
                return ago;
            }
        }
        return 0;
    }

    /**
     * True when {@code trackId} is among the last {@code n} plays.
     *
     * @param trackId track id
     * @param n recency exclude window
     * @return true when the track is inside the window
     */
    public synchronized boolean isWithinLast(String trackId, int n) {
        if (n <= 0) {
            return false;
        }
        int ago = playsAgo(trackId);
        return ago > 0 && ago <= n;
    }

    /**
     * Snapshot of recorded plays, oldest first.
     *
     * @return copy of the play order
     */
    public synchronized List<String> snapshot() {
        return List.copyOf(new ArrayList<>(plays));
    }

    /**
     * Number of recorded plays currently retained.
     *
     * @return history size
     */
    public synchronized int size() {
        return plays.size();
    }

    @Override
    public synchronized String toString() {
        return "RecencyHistory" + Objects.toString(plays);
    }
}
