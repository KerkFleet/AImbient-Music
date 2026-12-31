package com.kerkfleet.aimbientmusic.client.gui;

import java.util.List;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.MusicSystemManager;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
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
        int acceptY = FreePackConsentLayout.acceptY(this.height, bodyLines().size());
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
        graphics.drawCenteredString(
                this.font,
                this.title,
                this.width / 2,
                FreePackConsentLayout.titleY(this.height),
                0xFFFFFF);
        List<FormattedCharSequence> bodyLines = bodyLines();
        int bodyY = FreePackConsentLayout.bodyY(this.height);
        for (int i = 0; i < bodyLines.size(); i++) {
            graphics.drawCenteredString(
                    this.font,
                    bodyLines.get(i),
                    this.width / 2,
                    bodyY + i * FreePackConsentLayout.LINE_HEIGHT,
                    0xE0E0E0);
        }
        graphics.drawCenteredString(
                this.font,
                Component.translatable("aimbientmusic.consent.declineHint"),
                this.width / 2,
                FreePackConsentLayout.hintY(this.height, bodyLines.size()),
                0xE0E0E0);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    private List<FormattedCharSequence> bodyLines() {
        return this.font.split(
                Component.translatable("aimbientmusic.consent.body"),
                FreePackConsentLayout.wrapWidth(this.width));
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
