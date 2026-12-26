package com.kerkfleet.aimbientmusic.client.gather;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Client-safe line of sight from the player to a nearby entity.
 *
 * Uses {@code Level.clip} with collider blocks only. Dedicated-server boot
 * never loads this class from a client-gated gather path that already
 * requires a client level.
 */
public final class ClientHostileLos {

    private static final double HIT_EPSILON = 1.0e-3;

    private ClientHostileLos() {
    }

    /**
     * True when a collider clip from the viewer eye to the target eye misses
     * or lands at the target.
     *
     * @param miss            true when the clip reported {@link HitResult.Type#MISS}
     * @param hitDistance     distance from the viewer eye to the hit, ignored on miss
     * @param targetDistance  distance from the viewer eye to the target eye
     * @return true when the target is visible
     */
    public static boolean isClear(boolean miss, double hitDistance, double targetDistance) {
        if (miss) {
            return true;
        }
        if (Double.isNaN(hitDistance) || Double.isNaN(targetDistance) || targetDistance < 0.0) {
            return false;
        }
        return hitDistance + HIT_EPSILON >= targetDistance;
    }

    /**
     * Client-safe visibility using the viewer's level clip.
     *
     * @param viewer entity looking, typically the local player
     * @param target entity to test
     * @return true when no solid collider sits between the eyes
     */
    public static boolean hasLineOfSight(Entity viewer, Entity target) {
        if (viewer == null || target == null) {
            return false;
        }
        try {
            Vec3 from = viewer.getEyePosition();
            Vec3 to = target.getEyePosition();
            HitResult hit = viewer.level().clip(new ClipContext(
                    from,
                    to,
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    viewer));
            boolean miss = hit.getType() == HitResult.Type.MISS;
            return isClear(miss, from.distanceTo(hit.getLocation()), from.distanceTo(to));
        } catch (RuntimeException failure) {
            return false;
        }
    }
}
