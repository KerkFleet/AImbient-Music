package com.kerkfleet.aimbientmusic;

import java.util.Objects;
import java.util.function.Function;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;

/**
 * Client-installed factory for the live {@link AudioPlaybackPort}.
 *
 * {@link MusicSystemManager} stays free of {@code client/**} imports so a
 * dedicated server can load the manager class. Client setup installs the
 * OpenAL factory before {@link MusicSystemManager#getInstance()}.
 */
public final class ClientAudioPorts {

    private static volatile Function<IConfigurationManager, AudioPlaybackPort> factory;

    private ClientAudioPorts() {
    }

    /**
     * Installs the client playback factory. Dedicated servers never call this.
     *
     * @param next factory that builds the live playback port
     */
    public static void install(Function<IConfigurationManager, AudioPlaybackPort> next) {
        factory = Objects.requireNonNull(next, "factory cannot be null");
    }

    /**
     * Builds the production playback port from the installed factory.
     *
     * @param configManager YAML configuration, possibly null
     * @return live playback port
     */
    static AudioPlaybackPort create(IConfigurationManager configManager) {
        Function<IConfigurationManager, AudioPlaybackPort> installed = factory;
        if (installed == null) {
            throw new IllegalStateException(
                    "Client audio factory must be installed before MusicSystemManager starts");
        }
        return installed.apply(configManager);
    }

    /**
     * Clears the installed factory. Tests use this after production wiring checks.
     */
    static void reset() {
        factory = null;
    }
}
