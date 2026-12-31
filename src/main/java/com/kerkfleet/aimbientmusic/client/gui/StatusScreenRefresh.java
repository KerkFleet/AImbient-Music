package com.kerkfleet.aimbientmusic.client.gui;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.PlayerSettings;

/**
 * Reads status-screen state from config and the client shell.
 * Title Screen has no world or player, so this path never reads either.
 */
final class StatusScreenRefresh {

    private StatusScreenRefresh() {
    }

    /**
     * Snapshot and player settings for the status screen. A missing manager
     * or a failed read produces a safe default and does not throw.
     *
     * @return current status and settings
     */
    static Result read() {
        try {
            MusicSystemManager manager = AImbientMusic.getSystemManager();
            IConfigurationManager config = null;
            boolean ready = false;
            if (manager != null) {
                ready = manager.isInitialized();
                config = manager.getConfigManager();
            }
            ClientMusicShell shell = ClientMusicShell.get();
            String modeLine = manager == null
                    ? "Mode: Hosted (Creator-Funded Catalog)"
                    : manager.statusModeLine();
            boolean ownsMusic = shell.ownsMusic()
                    && manager != null
                    && manager.hasPlayableMusic();
            boolean hourlyCapped = manager != null && manager.byokGenerationCapped();
            boolean generationPaused = manager != null && manager.byokGenerationPaused();
            boolean hostedRateLimited = manager != null && manager.hostedRateLimited();
            boolean hostedSpendCapReached = manager != null && manager.hostedSpendCapReached();
            StatusSnapshot snapshot = StatusSnapshot.read(config, ready, shell.knownMusicModLoaded(),
                    shell.yieldPreference().hasOptedOut(), modeLine, ownsMusic,
                    hourlyCapped, generationPaused, hostedRateLimited, hostedSpendCapReached);
            return new Result(snapshot, PlayerSettings.load(config));
        } catch (Exception failure) {
            AImbientMusic.LOGGER.warn("Status screen refresh failed: {}", failure.getMessage());
            return new Result(StatusSnapshot.read(null, false, false, false), PlayerSettings.defaults());
        }
    }

    /**
     * Status lines and cycle-button settings from one refresh.
     *
     * @param snapshot status lines
     * @param playerSettings cycle-button settings
     */
    record Result(StatusSnapshot snapshot, PlayerSettings playerSettings) {
    }
}
