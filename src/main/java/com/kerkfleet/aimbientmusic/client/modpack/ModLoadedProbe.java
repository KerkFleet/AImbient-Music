package com.kerkfleet.aimbientmusic.client.modpack;

/**
 * Asks whether a mod id is loaded, without a compile-time dependency on that mod.
 */
@FunctionalInterface
public interface ModLoadedProbe {

    /**
     * @param modId Forge mod id
     * @return true when that mod is loaded
     */
    boolean isLoaded(String modId);
}
