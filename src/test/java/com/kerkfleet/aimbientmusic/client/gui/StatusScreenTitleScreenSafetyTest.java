package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Title Screen has no world. Status screen init, render, and refresh must not
 * assume an active player or level.
 */
class StatusScreenTitleScreenSafetyTest {

    private static final Path SCREEN = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AimbientStatusScreen.java");
    private static final Path REFRESH = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/client/gui/StatusScreenRefresh.java");

    @Test
    @DisplayName("Status screen refresh works with no manager, world, or player")
    void refreshDoesNotNeedWorldOrPlayer() {
        StatusScreenRefresh.Result result = StatusScreenRefresh.read();
        assertNotNull(result);
        assertNotNull(result.snapshot());
        assertNotNull(result.playerSettings());
        assertFalse(result.snapshot().messageKeys().isEmpty());
        assertTrue(result.snapshot().messageKeys().size() <= StatusScreenLayout.MAX_STATUS_MESSAGES);
    }

    @Test
    @DisplayName("Status screen init, render, and refresh never read a player or level")
    void initRenderAndRefreshDoNotAssumeWorld() throws Exception {
        String screen = Files.readString(SCREEN);
        String refresh = Files.readString(REFRESH);

        assertTrue(screen.contains("protected void init()"));
        assertTrue(screen.contains("public void render("));
        assertTrue(screen.contains("StatusScreenRefresh.read()"));
        assertTrue(screen.contains("this.minecraft.setScreen(this.parent)"));

        assertNoWorldAssumptions(screen, "AimbientStatusScreen");
        assertNoWorldAssumptions(refresh, "StatusScreenRefresh");

        String init = methodBody(screen, "protected void init()");
        String render = methodBody(screen, "public void render(");
        String refreshMethod = methodBody(screen, "private void refresh()");
        assertNoWorldAssumptions(init, "init");
        assertNoWorldAssumptions(render, "render");
        assertNoWorldAssumptions(refreshMethod, "refresh");
        assertTrue(init.contains("refresh()"));
        assertTrue(render.contains("snapshot.messageKeys()"));
        assertFalse(render.contains("minecraft.player"));
        assertFalse(render.contains("minecraft.level"));
    }

    private static void assertNoWorldAssumptions(String source, String label) {
        assertFalse(source.contains("minecraft.player"), label + " must not read minecraft.player");
        assertFalse(source.contains("minecraft.level"), label + " must not read minecraft.level");
        assertFalse(source.contains("LocalPlayer"), label + " must not use LocalPlayer");
        assertFalse(source.contains("ClientLevel"), label + " must not use ClientLevel");
        assertFalse(source.contains("getSingleplayerServer"), label + " must not assume a world");
        assertFalse(source.contains("hasSingleplayerServer"), label + " must not assume a world");
        assertFalse(source.contains("getConnection()"), label + " must not assume a network session");
    }

    private static String methodBody(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "missing " + signature);
        int brace = source.indexOf('{', start);
        assertTrue(brace > start);
        int depth = 0;
        for (int i = brace; i < source.length(); i++) {
            char ch = source.charAt(i);
            if (ch == '{') {
                depth++;
            } else if (ch == '}') {
                depth--;
                if (depth == 0) {
                    return source.substring(brace, i + 1);
                }
            }
        }
        throw new AssertionError("unclosed method " + signature);
    }
}
