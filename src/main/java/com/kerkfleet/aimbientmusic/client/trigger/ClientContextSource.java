package com.kerkfleet.aimbientmusic.client.trigger;

/**
 * Supplies one client-safe observation. Production uses the Minecraft
 * gatherer; tests use fakes.
 */
public interface ClientContextSource {

    /**
     * Returns true when a player and level exist.
     *
     * @return true when a snapshot can be built
     */
    boolean playerAndLevelPresent();

    /**
     * Reads the current client-safe observation.
     *
     * @return observation, or {@link RawClientObservation#unavailable()}
     */
    RawClientObservation read();
}
