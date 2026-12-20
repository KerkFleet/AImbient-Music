package com.kerkfleet.aimbientmusic.client.gui;

import java.nio.file.Path;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Status screen. It reads config and can open the config folder.
 * The music pipeline does not depend on this screen being opened.
 */
public class AimbientStatusScreen extends Screen {

    private final Screen parent;
    private StatusSnapshot snapshot = StatusSnapshot.read(null, false, false, false);
    private Button yieldButton;

    public AimbientStatusScreen(Screen parent) {
        super(Component.translatable("aimbientmusic.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        refresh();
        int center = this.width / 2;
        int y = this.height / 4 + 72;
        this.yieldButton = Button.builder(Component.translatable(snapshot.yieldToggleKey()), button -> onToggleYield())
                .bounds(center - 100, y, 200, 20)
                .build();
        addRenderableWidget(yieldButton);
        addRenderableWidget(Button.builder(Component.translatable("aimbientmusic.config.openFolder"),
                button -> onOpenFolder())
                .bounds(center - 100, y + 24, 200, 20)
                .build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(center - 100, y + 48, 200, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 20, 0xFFFFFF);
        int y = 40;
        for (String key : snapshot.messageKeys()) {
            graphics.drawCenteredString(this.font, Component.translatable(key), this.width / 2, y, 0xE0E0E0);
            y += 12;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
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
            snapshot = StatusSnapshot.read(config, ready, shell.knownMusicModLoaded(),
                    shell.yieldPreference().hasOptedOut());
        } catch (Exception failure) {
            AImbientMusic.LOGGER.warn("Status screen refresh failed: {}", failure.getMessage());
            snapshot = StatusSnapshot.read(null, false, false, false);
        }
    }
}
