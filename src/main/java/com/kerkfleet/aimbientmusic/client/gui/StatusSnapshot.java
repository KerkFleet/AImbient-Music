package com.kerkfleet.aimbientmusic.client.gui;

import java.util.ArrayList;
import java.util.List;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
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

    private StatusSnapshot(boolean systemReady, boolean configAvailable, boolean disableVanillaMusic,
            boolean debugLogging, boolean knownMusicModLoaded, boolean optedOutOfYielding,
            MusicChannelAction channelAction, String modeLine) {
        this.systemReady = systemReady;
        this.configAvailable = configAvailable;
        this.disableVanillaMusic = disableVanillaMusic;
        this.debugLogging = debugLogging;
        this.knownMusicModLoaded = knownMusicModLoaded;
        this.optedOutOfYielding = optedOutOfYielding;
        this.channelAction = channelAction;
        this.modeLine = modeLine == null || modeLine.isBlank()
                ? "Mode: Hosted (Free Music Pack)"
                : modeLine;
    }

    public static StatusSnapshot read(IConfigurationManager config, boolean systemReady,
            boolean knownMusicModLoaded, boolean optedOutOfYielding) {
        return read(config, systemReady, knownMusicModLoaded, optedOutOfYielding,
                "Mode: Hosted (Free Music Pack)");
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
        return new StatusSnapshot(systemReady, configAvailable, disableVanilla, debug,
                knownMusicModLoaded, optedOutOfYielding, action, modeLine);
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
        keys.add(systemReady ? "aimbientmusic.status.systemReady" : "aimbientmusic.status.systemNotReady");
        if (!configAvailable) {
            keys.add("aimbientmusic.status.configMissing");
        } else {
            keys.add(disableVanillaMusic
                    ? "aimbientmusic.status.vanillaDisabled"
                    : "aimbientmusic.status.vanillaKept");
            keys.add(MODE_LINE_KEY);
        }
        keys.add(yieldMessageKey());
        return List.copyOf(keys);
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
        return "aimbientmusic.status.yield.none";
    }
}
