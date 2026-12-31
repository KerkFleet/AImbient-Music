package com.kerkfleet.aimbientmusic.client.gui;

import java.util.ArrayList;
import java.util.List;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.configuration.PlayerSettings;
import com.kerkfleet.aimbientmusic.client.modpack.MusicChannelAction;
import com.kerkfleet.aimbientmusic.client.modpack.MusicChannelPolicy;

/**
 * Read-only status for the client screen. A missing manager or a failed config read
 * produces a safe snapshot and does not throw.
 */
public final class StatusSnapshot {

    private final boolean systemReady;
    private final boolean configAvailable;
    private final boolean disableVanillaMusic;
    private final boolean debugLogging;
    private final boolean knownMusicModLoaded;
    private final boolean optedOutOfYielding;
    private final MusicChannelAction channelAction;
    private final String modeLine;
    private final boolean ownsMusic;
    private final boolean hourlyCapped;
    private final boolean generationPaused;
    private final boolean hostedRateLimited;
    private final boolean hostedSpendCapReached;
    private final boolean playerEnabled;

    private StatusSnapshot(boolean systemReady, boolean configAvailable, boolean disableVanillaMusic,
            boolean debugLogging, boolean knownMusicModLoaded, boolean optedOutOfYielding,
            MusicChannelAction channelAction, String modeLine, boolean ownsMusic) {
        this(systemReady, configAvailable, disableVanillaMusic, debugLogging, knownMusicModLoaded,
                optedOutOfYielding, channelAction, modeLine, ownsMusic, false, false, false, false);
    }

    private StatusSnapshot(boolean systemReady, boolean configAvailable, boolean disableVanillaMusic,
            boolean debugLogging, boolean knownMusicModLoaded, boolean optedOutOfYielding,
            MusicChannelAction channelAction, String modeLine, boolean ownsMusic,
            boolean hourlyCapped, boolean generationPaused) {
        this(systemReady, configAvailable, disableVanillaMusic, debugLogging, knownMusicModLoaded,
                optedOutOfYielding, channelAction, modeLine, ownsMusic, hourlyCapped, generationPaused,
                false, false);
    }

    private StatusSnapshot(boolean systemReady, boolean configAvailable, boolean disableVanillaMusic,
            boolean debugLogging, boolean knownMusicModLoaded, boolean optedOutOfYielding,
            MusicChannelAction channelAction, String modeLine, boolean ownsMusic,
            boolean hourlyCapped, boolean generationPaused,
            boolean hostedRateLimited, boolean hostedSpendCapReached) {
        this(systemReady, configAvailable, disableVanillaMusic, debugLogging, knownMusicModLoaded,
                optedOutOfYielding, channelAction, modeLine, ownsMusic, hourlyCapped, generationPaused,
                hostedRateLimited, hostedSpendCapReached, true);
    }

    private StatusSnapshot(boolean systemReady, boolean configAvailable, boolean disableVanillaMusic,
            boolean debugLogging, boolean knownMusicModLoaded, boolean optedOutOfYielding,
            MusicChannelAction channelAction, String modeLine, boolean ownsMusic,
            boolean hourlyCapped, boolean generationPaused,
            boolean hostedRateLimited, boolean hostedSpendCapReached, boolean playerEnabled) {
        this.systemReady = systemReady;
        this.configAvailable = configAvailable;
        this.disableVanillaMusic = disableVanillaMusic;
        this.debugLogging = debugLogging;
        this.knownMusicModLoaded = knownMusicModLoaded;
        this.optedOutOfYielding = optedOutOfYielding;
        this.channelAction = channelAction;
        this.modeLine = modeLine == null || modeLine.isBlank()
                ? "Mode: Hosted (Creator-Funded Catalog)"
                : modeLine;
        this.ownsMusic = ownsMusic;
        this.hourlyCapped = hourlyCapped;
        this.generationPaused = generationPaused;
        this.hostedRateLimited = hostedRateLimited;
        this.hostedSpendCapReached = hostedSpendCapReached;
        this.playerEnabled = playerEnabled;
    }

    public static StatusSnapshot read(IConfigurationManager config, boolean systemReady,
            boolean knownMusicModLoaded, boolean optedOutOfYielding) {
        return read(config, systemReady, knownMusicModLoaded, optedOutOfYielding,
                "Mode: Hosted (Creator-Funded Catalog)");
    }

    public static StatusSnapshot read(IConfigurationManager config, boolean systemReady,
            boolean knownMusicModLoaded, boolean optedOutOfYielding, String modeLine) {
        boolean disableVanilla = false;
        boolean debug = false;
        boolean configAvailable = false;
        if (config != null) {
            try {
                disableVanilla = Boolean.TRUE.equals(
                        config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC));
                debug = Boolean.TRUE.equals(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING));
                configAvailable = true;
            } catch (Exception failure) {
                AImbientMusic.LOGGER.warn("Status screen could not read config: {}", failure.getMessage());
            }
        }
        MusicChannelAction action = MusicChannelPolicy.decide(disableVanilla, knownMusicModLoaded, optedOutOfYielding);
        boolean ownsMusic = systemReady && disableVanilla;
        if (modeLine != null && modeLine.contains("vanilla music active")) {
            ownsMusic = false;
        }
        boolean playerEnabled = PlayerSettings.load(config).enabled();
        return new StatusSnapshot(systemReady, configAvailable, disableVanilla, debug,
                knownMusicModLoaded, optedOutOfYielding, action, modeLine, ownsMusic,
                false, false, false, false, playerEnabled);
    }

    public static StatusSnapshot read(IConfigurationManager config, boolean systemReady,
            boolean knownMusicModLoaded, boolean optedOutOfYielding, String modeLine, boolean ownsMusic) {
        StatusSnapshot snapshot = read(config, systemReady, knownMusicModLoaded, optedOutOfYielding, modeLine);
        return new StatusSnapshot(snapshot.systemReady, snapshot.configAvailable, snapshot.disableVanillaMusic,
                snapshot.debugLogging, snapshot.knownMusicModLoaded, snapshot.optedOutOfYielding,
                snapshot.channelAction, snapshot.modeLine, ownsMusic, false, false, false, false,
                snapshot.playerEnabled);
    }

    /**
     * Status snapshot that also reports BYOK hourly-cap or failure-pause state.
     * At most one extra line is added so the compact viewport still fits.
     *
     * @param hourlyCapped true when BYOK is at the rolling-hour cap
     * @param generationPaused true when BYOK is paused after repeated failures
     * @return snapshot
     */
    public static StatusSnapshot read(IConfigurationManager config, boolean systemReady,
            boolean knownMusicModLoaded, boolean optedOutOfYielding, String modeLine, boolean ownsMusic,
            boolean hourlyCapped, boolean generationPaused) {
        StatusSnapshot snapshot = read(config, systemReady, knownMusicModLoaded, optedOutOfYielding,
                modeLine, ownsMusic);
        return new StatusSnapshot(snapshot.systemReady, snapshot.configAvailable, snapshot.disableVanillaMusic,
                snapshot.debugLogging, snapshot.knownMusicModLoaded, snapshot.optedOutOfYielding,
                snapshot.channelAction, snapshot.modeLine, ownsMusic, hourlyCapped, generationPaused,
                false, false, snapshot.playerEnabled);
    }

    /**
     * Status snapshot that also reports Hosted rate-limit or spend-cap state.
     * At most one extra line is added so the compact viewport still fits.
     *
     * @param hourlyCapped true when BYOK is at the rolling-hour cap
     * @param generationPaused true when BYOK is paused after repeated failures
     * @param hostedRateLimited true when Hosted {@code Retry-After} is active
     * @param hostedSpendCapReached true when Hosted generation is spend-capped
     * @return snapshot
     */
    public static StatusSnapshot read(IConfigurationManager config, boolean systemReady,
            boolean knownMusicModLoaded, boolean optedOutOfYielding, String modeLine, boolean ownsMusic,
            boolean hourlyCapped, boolean generationPaused,
            boolean hostedRateLimited, boolean hostedSpendCapReached) {
        StatusSnapshot snapshot = read(config, systemReady, knownMusicModLoaded, optedOutOfYielding,
                modeLine, ownsMusic);
        return new StatusSnapshot(snapshot.systemReady, snapshot.configAvailable, snapshot.disableVanillaMusic,
                snapshot.debugLogging, snapshot.knownMusicModLoaded, snapshot.optedOutOfYielding,
                snapshot.channelAction, snapshot.modeLine, ownsMusic, hourlyCapped, generationPaused,
                hostedRateLimited, hostedSpendCapReached, snapshot.playerEnabled);
    }

    public boolean systemReady() {
        return systemReady;
    }

    public boolean configAvailable() {
        return configAvailable;
    }

    public boolean disableVanillaMusic() {
        return disableVanillaMusic;
    }

    public boolean debugLogging() {
        return debugLogging;
    }

    public boolean knownMusicModLoaded() {
        return knownMusicModLoaded;
    }

    public boolean optedOutOfYielding() {
        return optedOutOfYielding;
    }

    public MusicChannelAction channelAction() {
        return channelAction;
    }

    public String modeLine() {
        return modeLine;
    }

    public List<String> messageKeys() {
        List<String> keys = new ArrayList<>();
        if (!playerEnabled) {
            keys.add("aimbientmusic.status.disabled");
        } else {
            keys.add(systemReady ? "aimbientmusic.status.systemReady" : "aimbientmusic.status.systemNotReady");
        }
        if (!configAvailable) {
            keys.add("aimbientmusic.status.configMissing");
        } else {
            keys.add(disableVanillaMusic && ownsMusic
                    ? "aimbientmusic.status.vanillaDisabled"
                    : "aimbientmusic.status.vanillaKept");
            keys.add(MODE_LINE_KEY);
        }
        String generationKey = generationPauseKey();
        if (generationKey != null) {
            keys.add(generationKey);
        }
        keys.add(yieldMessageKey());
        return List.copyOf(keys);
    }

    private String generationPauseKey() {
        if (generationPaused) {
            return "aimbientmusic.status.byokPaused";
        }
        if (hourlyCapped) {
            return "aimbientmusic.status.byokHourlyCap";
        }
        if (hostedSpendCapReached) {
            return "aimbientmusic.status.hostedSpendCap";
        }
        if (hostedRateLimited) {
            return "aimbientmusic.status.hostedRateLimited";
        }
        return null;
    }

    static final String MODE_LINE_KEY = "aimbientmusic.status.modeLine";

    public String yieldToggleKey() {
        return optedOutOfYielding
                ? "aimbientmusic.status.yield.toggleOff"
                : "aimbientmusic.status.yield.toggleOn";
    }

    private String yieldMessageKey() {
        if (knownMusicModLoaded) {
            return "aimbientmusic.status.yield.active";
        }
        if (optedOutOfYielding) {
            return "aimbientmusic.status.yield.optedOut";
        }
        if (!ownsMusic) {
            return "aimbientmusic.status.yield.noneLeftRunning";
        }
        return "aimbientmusic.status.yield.none";
    }
}
