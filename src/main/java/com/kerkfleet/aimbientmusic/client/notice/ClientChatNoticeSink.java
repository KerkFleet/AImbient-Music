package com.kerkfleet.aimbientmusic.client.notice;

import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Client-only chat sink. Posts a translated line to the local player.
 * Dedicated servers never load this class.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientChatNoticeSink implements NoticeSink {

    @Override
    public void post(String langKey) {
        if (langKey == null || langKey.isBlank()) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        player.displayClientMessage(
                Component.literal(SessionErrorHub.CHAT_PREFIX).append(Component.translatable(langKey)),
                false);
    }
}
