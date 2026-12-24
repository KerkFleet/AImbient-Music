package com.kerkfleet.aimbientmusic.client.gui;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.MusicSystemManager;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * One-time Hosted consent screen for Free Music Pack downloads.
 * Closing without a choice leaves downloads blocked. Dedicated servers never
 * load this class.
 */
@OnlyIn(Dist.CLIENT)
public class FreePackConsentScreen extends Screen {

    private static final int BUTTON_WIDTH = 220;
    private static final int BUTTON_HEIGHT = 20;

    public FreePackConsentScreen() {
        super(Component.translatable("aimbientmusic.consent.title"));
    }

    @Override
    protected void init() {
        int buttonX = this.width / 2 - BUTTON_WIDTH / 2;
        int acceptY = this.height / 2 + 8;
        addRenderableWidget(Button.builder(
                Component.translatable("aimbientmusic.consent.accept"),
                button -> onAccept())
                .bounds(buttonX, acceptY, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(
                Component.translatable("aimbientmusic.consent.decline"),
                button -> onDecline())
                .bounds(buttonX, acceptY + 24, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 48, 0xFFFFFF);
        graphics.drawCenteredString(
                this.font,
                Component.translatable("aimbientmusic.consent.body"),
                this.width / 2,
                this.height / 2 - 28,
                0xE0E0E0);
        graphics.drawCenteredString(
                this.font,
                Component.translatable("aimbientmusic.consent.declineHint"),
                this.width / 2,
                this.height / 2 - 16,
                0xE0E0E0);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    private void onAccept() {
        MusicSystemManager manager = AImbientMusic.getSystemManager();
        if (manager != null) {
            manager.acceptFreePackDownload();
        }
        closeScreen();
    }

    private void onDecline() {
        MusicSystemManager manager = AImbientMusic.getSystemManager();
        if (manager != null) {
            manager.declineFreePackDownload();
        }
        closeScreen();
    }

    private void closeScreen() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }
}
