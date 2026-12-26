package com.kerkfleet.aimbientmusic.configuration;

/**
 * Reads the master debug switch and per-component log flags.
 * Noisy per-tick lines stay off unless both {@code enable_logging} and the
 * matching {@code log_components.*} flag are true.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class DebugLogFlags {

    private DebugLogFlags() {
    }

    /**
     * @param config configuration manager, or null
     * @return true when {@code music_system.debug.enable_logging} is true
     */
    public static boolean masterEnabled(IConfigurationManager config) {
        return flag(config, MusicConfigDefaults.Debug.ENABLE_LOGGING);
    }

    /**
     * @param config    configuration manager, or null
     * @param component component flag under {@code music_system.debug.log_components}
     * @return true when debug logging and that component flag are both true
     */
    public static boolean componentEnabled(
            IConfigurationManager config, ConfigPath<Boolean> component) {
        return masterEnabled(config) && flag(config, component);
    }

    private static boolean flag(IConfigurationManager config, ConfigPath<Boolean> path) {
        if (config == null || path == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(config.getConfig(path));
        } catch (RuntimeException failure) {
            return false;
        }
    }
}
