package com.kerkfleet.aimbientmusic;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameStateGatherer;

/**
 * Creates the client game-state gatherer after configuration is ready.
 *
 * Client startup installs the factory. Common code never names a client class.
 */
@FunctionalInterface
public interface IGameStateGathererFactory {

    /**
     * Builds a gatherer bound to the live configuration.
     *
     * @param configManager configuration used for gather radii and flags
     * @return a gatherer for the current client session
     */
    IGameStateGatherer create(IConfigurationManager configManager);
}
