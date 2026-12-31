package com.kerkfleet.aimbientmusic.client.gather;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Marks slime and magma-cube children created when a larger mob of the same
 * type disappears. Children stay off the mob-count until they trade damage.
 */
public final class SplitSlimeTracker {

    private final Map<Integer, SlimeSighting> previous = new HashMap<>();
    private final Set<Integer> splitChildren = new HashSet<>();

    /**
     * Updates split-child ids from this scan and damage memory.
     *
     * @param samples scanned mobs
     * @param memory  damage memory
     * @param nowMillis gather clock
     * @return children still waiting to trade damage
     */
    public Set<Integer> observe(
            List<AggroMobSample> samples, ClientCombatMemory memory, long nowMillis) {
        Map<Integer, SlimeSighting> current = new HashMap<>();
        if (samples != null) {
            for (AggroMobSample sample : samples) {
                if (sample == null || sample.slimeSize() < 1 || !sample.alive()) {
                    continue;
                }
                current.put(sample.entityId(), new SlimeSighting(
                        sample.entityTypeId(), sample.slimeSize()));
            }
        }
        markNewChildren(current);
        splitChildren.retainAll(current.keySet());
        if (memory != null) {
            splitChildren.removeIf(id -> {
                long age = memory.millisSinceDamageTraded(id, nowMillis);
                return age >= 0L;
            });
        }
        previous.clear();
        previous.putAll(current);
        return Set.copyOf(splitChildren);
    }

    /**
     * Clears split tracking.
     */
    public void reset() {
        previous.clear();
        splitChildren.clear();
    }

    private void markNewChildren(Map<Integer, SlimeSighting> current) {
        Set<String> splitTypes = new HashSet<>();
        for (Map.Entry<Integer, SlimeSighting> entry : previous.entrySet()) {
            if (!current.containsKey(entry.getKey()) && entry.getValue().size() > 1) {
                splitTypes.add(entry.getValue().entityTypeId());
            }
        }
        if (splitTypes.isEmpty()) {
            return;
        }
        for (Map.Entry<Integer, SlimeSighting> entry : current.entrySet()) {
            if (previous.containsKey(entry.getKey())) {
                continue;
            }
            SlimeSighting child = entry.getValue();
            if (!splitTypes.contains(child.entityTypeId())) {
                continue;
            }
            int parentSize = largestRemovedSize(child.entityTypeId(), current);
            if (child.size() < parentSize) {
                splitChildren.add(entry.getKey());
            }
        }
    }

    private int largestRemovedSize(String entityTypeId, Map<Integer, SlimeSighting> current) {
        int largest = 1;
        for (Map.Entry<Integer, SlimeSighting> entry : previous.entrySet()) {
            if (current.containsKey(entry.getKey())) {
                continue;
            }
            SlimeSighting sighting = entry.getValue();
            if (!entityTypeId.equals(sighting.entityTypeId()) || sighting.size() <= largest) {
                continue;
            }
            largest = sighting.size();
        }
        return largest;
    }

    private record SlimeSighting(String entityTypeId, int size) {
    }
}
