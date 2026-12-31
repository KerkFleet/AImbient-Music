package com.kerkfleet.aimbientmusic.client.gui;

import java.nio.file.Path;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.configuration.CredentialsFile;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.PlayerSettings;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Status screen. It reads config, can open the config folder, and can open
 * the account sign-in screen. The music pipeline does not depend on this
 * screen being opened. Cycle buttons persist the player settings to YAML
 * immediately. Title Screen has no world, so init, render, and refresh never
 * read a player or level. Docs opens a confirm screen for the hardcoded docs
 * URL. Done and Esc return to the parent screen.
 */
@OnlyIn(Dist.CLIENT)
public class AimbientStatusScreen extends Screen {

    private final Screen parent;
    private StatusSnapshot snapshot = StatusSnapshot.read(null, false, false, false);
    private PlayerSettings playerSettings = PlayerSettings.defaults();
    private Button yieldButton;
    private Button musicFrequencyButton;
    private Button trackLengthButton;
    private Button generationFrequencyButton;
    private Button combatIntensityButton;

    public AimbientStatusScreen(Screen parent) {
        super(Component.translatable("aimbientmusic.config.title"));
        this.parent = parent;
    }

    /**
     * Parent screen restored on Done or Esc. {@code null} when opened by the
     * in-world keybind.
     *
     * @return parent screen, or {@code null}
     */
    Screen parentScreen() {
        return parent;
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
        this.combatIntensityButton = cycleButton(buttonX,
                StatusScreenLayout.buttonY(messages, StatusScreenLayout.COMBAT_INTENSITY_BUTTON_INDEX),
                buttonWidth, combatIntensityLabel(),
                button -> cycleSetting(PlayerSettings::cycleCombatIntensity));
        addRenderableWidget(musicFrequencyButton);
        addRenderableWidget(trackLengthButton);
        addRenderableWidget(generationFrequencyButton);
        addRenderableWidget(combatIntensityButton);
        this.yieldButton = Button.builder(Component.translatable(snapshot.yieldToggleKey()), button -> onToggleYield())
                .bounds(buttonX, StatusScreenLayout.buttonY(messages, StatusScreenLayout.YIELD_BUTTON_INDEX),
                        buttonWidth, buttonHeight)
                .build();
        addRenderableWidget(yieldButton);
        int splitY = StatusScreenLayout.buttonY(messages, StatusScreenLayout.CONFIG_FOLDER_BUTTON_INDEX);
        int splitWidth = StatusScreenLayout.splitButtonWidth();
        addRenderableWidget(Button.builder(Component.translatable("aimbientmusic.config.openFolder"),
                button -> onOpenFolder())
                .bounds(StatusScreenLayout.splitLeftX(this.width), splitY, splitWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(accountButtonLabel(), button -> onOpenAccount())
                .bounds(StatusScreenLayout.splitRightX(this.width), splitY, splitWidth, buttonHeight)
                .build());
        int doneY = StatusScreenLayout.buttonY(messages, StatusScreenLayout.DONE_BUTTON_INDEX);
        addRenderableWidget(Button.builder(Component.translatable(StatusScreenLayout.DOCS_LANG_KEY),
                button -> onOpenDocs())
                .bounds(StatusScreenLayout.splitLeftX(this.width), doneY, splitWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(StatusScreenLayout.splitRightX(this.width), doneY, splitWidth, buttonHeight)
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

    private void onOpenAccount() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(new AccountSignInScreen(this));
        }
    }

    /**
     * Opens Minecraft's confirm-link screen for the hardcoded docs URL.
     * Title Screen has no world, so this path never reads a player or level.
     */
    private void onOpenDocs() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(new ConfirmLinkScreen(this::onDocsLinkClosed, DocsLink.URL, true));
        }
    }

    /**
     * Confirm opens the docs URL in the system browser. Cancel returns here.
     * After either choice, the status screen is restored.
     *
     * @param confirmed true when the player chose Yes
     */
    private void onDocsLinkClosed(boolean confirmed) {
        DocsLink.openIfConfirmed(confirmed, this::openDocsInBrowser);
        if (this.minecraft != null) {
            this.minecraft.setScreen(this);
        }
    }

    private void openDocsInBrowser(String url) {
        try {
            Util.getPlatform().openUri(url);
        } catch (RuntimeException failure) {
            AImbientMusic.LOGGER.debug("Could not open a browser");
        }
    }

    private Component accountButtonLabel() {
        return Component.translatable(StatusScreenLayout.accountButtonLangKey(hasSavedAccountToken()));
    }

    /**
     * Saved-token presence from the credentials file. Init re-reads this after
     * Back or Done returns from the account screen. Title Screen has no world,
     * so this path never reads a player or level.
     *
     * @return true when a hosted account token is saved
     */
    private boolean hasSavedAccountToken() {
        try {
            return CredentialsFile.load(Path.of(ConfigFolderOpener.CONFIG_DIRECTORY)).hasHostedAccountToken();
        } catch (Exception failure) {
            AImbientMusic.LOGGER.warn("Could not read saved account token: {}", failure.getMessage());
            return false;
        }
    }

    private void refresh() {
        StatusScreenRefresh.Result result = StatusScreenRefresh.read();
        snapshot = result.snapshot();
        playerSettings = result.playerSettings();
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
        if (combatIntensityButton != null) {
            combatIntensityButton.setMessage(combatIntensityLabel());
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

    private Component combatIntensityLabel() {
        return Component.translatable("aimbientmusic.status.combatIntensity",
                PlayerSettings.displayLabel(playerSettings.combatIntensity()));
    }

    @FunctionalInterface
    private interface SettingCycle {
        PlayerSettings apply(IConfigurationManager config);
    }
}
