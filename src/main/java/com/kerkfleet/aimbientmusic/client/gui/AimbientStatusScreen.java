package com.kerkfleet.aimbientmusic.client.gui;

import java.nio.file.Path;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.PlayerSettings;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Status screen. It reads config and can open the config folder.
 * The music pipeline does not depend on this screen being opened.
 * Cycle buttons persist the player settings to YAML immediately.
 */
public class AimbientStatusScreen extends Screen {

    private final Screen parent;
    private StatusSnapshot snapshot = StatusSnapshot.read(null, false, false, false);
    private PlayerSettings playerSettings = PlayerSettings.defaults();
    private Button yieldButton;
    private Button musicFrequencyButton;
    private Button trackLengthButton;
    private Button generationFrequencyButton;

    public AimbientStatusScreen(Screen parent) {
        super(Component.translatable("aimbientmusic.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        refresh();
        int messages = snapshot.messageKeys().size();
        int buttonX = StatusScreenLayout.buttonX(this.width);
        int buttonWidth = StatusScreenLayout.buttonWidth();
        int buttonHeight = StatusScreenLayout.BUTTON_HEIGHT;
        this.musicFrequencyButton = cycleButton(buttonX, StatusScreenLayout.buttonY(messages, 0),
                buttonWidth, musicFrequencyLabel(),
                button -> cycleSetting(PlayerSettings::cycleMusicFrequency));
        this.trackLengthButton = cycleButton(buttonX, StatusScreenLayout.buttonY(messages, 1),
                buttonWidth, trackLengthLabel(),
                button -> cycleSetting(PlayerSettings::cycleTrackLength));
        this.generationFrequencyButton = cycleButton(buttonX,
                StatusScreenLayout.buttonY(messages, StatusScreenLayout.GENERATION_FREQUENCY_BUTTON_INDEX),
                buttonWidth, generationFrequencyLabel(),
                button -> cycleSetting(PlayerSettings::cycleGenerationFrequency));
        addRenderableWidget(musicFrequencyButton);
        addRenderableWidget(trackLengthButton);
        addRenderableWidget(generationFrequencyButton);
        this.yieldButton = Button.builder(Component.translatable(snapshot.yieldToggleKey()), button -> onToggleYield())
                .bounds(buttonX, StatusScreenLayout.buttonY(messages, StatusScreenLayout.YIELD_BUTTON_INDEX),
                        buttonWidth, buttonHeight)
                .build();
        addRenderableWidget(yieldButton);
        addRenderableWidget(Button.builder(Component.translatable("aimbientmusic.config.openFolder"),
                button -> onOpenFolder())
                .bounds(buttonX, StatusScreenLayout.buttonY(messages, StatusScreenLayout.CONFIG_FOLDER_BUTTON_INDEX),
                        buttonWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(buttonX, StatusScreenLayout.buttonY(messages, StatusScreenLayout.DONE_BUTTON_INDEX),
                        buttonWidth, buttonHeight)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, StatusScreenLayout.TITLE_Y, 0xFFFFFF);
        int y = StatusScreenLayout.MESSAGE_START_Y;
        for (String key : snapshot.messageKeys()) {
            Component line = StatusSnapshot.MODE_LINE_KEY.equals(key)
                    ? Component.literal(snapshot.modeLine())
                    : Component.translatable(key);
            graphics.drawCenteredString(this.font, line, this.width / 2, y, 0xE0E0E0);
            y += StatusScreenLayout.MESSAGE_LINE_HEIGHT;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    private Button cycleButton(int x, int y, int width, Component label, Button.OnPress onPress) {
        return Button.builder(label, onPress)
                .bounds(x, y, width, StatusScreenLayout.BUTTON_HEIGHT)
                .build();
    }

    private void cycleSetting(SettingCycle cycle) {
        try {
            IConfigurationManager config = configManager();
            if (config == null) {
                return;
            }
            playerSettings = cycle.apply(config);
            refreshSettingButtons();
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Could not update player settings", failure);
        }
    }

    private void onToggleYield() {
        try {
            YieldPreference preference = ClientMusicShell.get().yieldPreference();
            preference.setOptedOut(!preference.hasOptedOut());
            preference.save(Path.of(ConfigFolderOpener.CONFIG_DIRECTORY));
            refresh();
            if (yieldButton != null) {
                yieldButton.setMessage(Component.translatable(snapshot.yieldToggleKey()));
            }
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Could not update yield preference", failure);
        }
    }

    private void onOpenFolder() {
        ConfigFolderOpener.open(Path.of(ConfigFolderOpener.CONFIG_DIRECTORY), path -> {
            Util.getPlatform().openFile(path.toFile());
        });
    }

    private void refresh() {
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
                    ? "Mode: Hosted (Free Music Pack)"
                    : manager.statusModeLine();
            boolean ownsMusic = shell.ownsMusic()
                    && manager != null
                    && manager.hasPlayableMusic();
            boolean hourlyCapped = manager != null && manager.byokGenerationCapped();
            boolean generationPaused = manager != null && manager.byokGenerationPaused();
            boolean hostedRateLimited = manager != null && manager.hostedRateLimited();
            boolean hostedSpendCapReached = manager != null && manager.hostedSpendCapReached();
            snapshot = StatusSnapshot.read(config, ready, shell.knownMusicModLoaded(),
                    shell.yieldPreference().hasOptedOut(), modeLine, ownsMusic,
                    hourlyCapped, generationPaused, hostedRateLimited, hostedSpendCapReached);
            playerSettings = PlayerSettings.load(config);
        } catch (Exception failure) {
            AImbientMusic.LOGGER.warn("Status screen refresh failed: {}", failure.getMessage());
            snapshot = StatusSnapshot.read(null, false, false, false);
            playerSettings = PlayerSettings.defaults();
        }
    }

    private IConfigurationManager configManager() {
        MusicSystemManager manager = AImbientMusic.getSystemManager();
        if (manager == null) {
            return null;
        }
        return manager.getConfigManager();
    }

    private void refreshSettingButtons() {
        if (musicFrequencyButton != null) {
            musicFrequencyButton.setMessage(musicFrequencyLabel());
        }
        if (trackLengthButton != null) {
            trackLengthButton.setMessage(trackLengthLabel());
        }
        if (generationFrequencyButton != null) {
            generationFrequencyButton.setMessage(generationFrequencyLabel());
        }
    }

    private Component musicFrequencyLabel() {
        return Component.translatable("aimbientmusic.status.musicFrequency",
                PlayerSettings.displayLabel(playerSettings.musicFrequency().yamlValue()));
    }

    private Component trackLengthLabel() {
        return Component.translatable("aimbientmusic.status.trackLength",
                PlayerSettings.displayLabel(playerSettings.trackLength().yamlValue()));
    }

    private Component generationFrequencyLabel() {
        return Component.translatable("aimbientmusic.status.generationFrequency",
                playerSettings.generationFrequency());
    }

    @FunctionalInterface
    private interface SettingCycle {
        PlayerSettings apply(IConfigurationManager config);
    }
}
