package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Docs opens ConfirmLinkScreen for the hardcoded URL. Confirm opens the
 * browser. Cancel returns to the status screen. No world is required.
 */
class DocsLinkConfirmTest {

    private static final Path SCREEN = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AimbientStatusScreen.java");
    private static final Path DOCS_LINK = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/client/gui/DocsLink.java");

    @Test
    @DisplayName("Docs URL is the hardcoded https://aimbientmusic.com/docs constant")
    void docsUrlIsHardcodedConstant() throws Exception {
        assertEquals("https://aimbientmusic.com/docs", DocsLink.URL);
        String helper = Files.readString(DOCS_LINK);
        assertTrue(helper.contains("https://aimbientmusic.com/docs"));
        assertFalse(helper.contains("HttpURLConnection"));
        assertFalse(helper.contains("HttpClient"));
        assertFalse(helper.contains("openConnection"));
        assertFalse(helper.contains("URI.create"));
    }

    @Test
    @DisplayName("Confirm opens the browser for the docs URL; cancel does not")
    void confirmOpensBrowserAndCancelDoesNot() {
        List<String> opened = new ArrayList<>();

        assertTrue(DocsLink.openIfConfirmed(true, opened::add));
        assertEquals(List.of("https://aimbientmusic.com/docs"), opened);

        opened.clear();
        assertFalse(DocsLink.openIfConfirmed(false, opened::add));
        assertTrue(opened.isEmpty());
        assertFalse(DocsLink.openIfConfirmed(true, null));
    }

    @Test
    @DisplayName("Clicking Docs opens ConfirmLinkScreen with the hardcoded URL")
    void clickingDocsOpensConfirmLinkScreen() throws Exception {
        String screen = Files.readString(SCREEN);
        assertTrue(screen.contains("new ConfirmLinkScreen(this::onDocsLinkClosed, DocsLink.URL, true)"));
        assertTrue(screen.contains("DocsLink.URL"));
        assertTrue(screen.contains("onOpenDocs"));
        assertFalse(screen.contains("openUri(DocsLink.URL)"));
        String openDocs = methodBody(screen, "private void onOpenDocs()");
        assertTrue(openDocs.contains("ConfirmLinkScreen"));
        assertTrue(openDocs.contains("DocsLink.URL"));
        assertFalse(openDocs.contains("openUri"));
        assertFalse(openDocs.contains("minecraft.player"));
        assertFalse(openDocs.contains("minecraft.level"));
    }

    @Test
    @DisplayName("Confirm opens the browser; cancel returns to the status screen")
    void confirmAndCancelReturnToStatusScreen() throws Exception {
        String screen = Files.readString(SCREEN);
        String closed = methodBody(screen, "private void onDocsLinkClosed(boolean confirmed)");
        assertTrue(closed.contains("DocsLink.openIfConfirmed(confirmed, this::openDocsInBrowser)"));
        assertTrue(closed.contains("this.minecraft.setScreen(this)"));
        assertFalse(closed.contains("this.parent"));

        String browser = methodBody(screen, "private void openDocsInBrowser(String url)");
        assertTrue(browser.contains("Util.getPlatform().openUri(url)"));
        assertFalse(browser.contains("minecraft.player"));
        assertFalse(browser.contains("minecraft.level"));
        assertFalse(screen.contains("minecraft.player"));
        assertFalse(screen.contains("minecraft.level"));
        assertTrue(screen.contains("@OnlyIn(Dist.CLIENT)"));
    }

    @Test
    @DisplayName("Docs confirm path works with no world loaded")
    void docsConfirmWorksWithNoWorldLoaded() throws Exception {
        String screen = Files.readString(SCREEN);
        String init = methodBody(screen, "protected void init()");
        assertTrue(init.contains("onOpenDocs"));
        assertFalse(init.contains("minecraft.player"));
        assertFalse(init.contains("minecraft.level"));
        assertFalse(screen.contains("LocalPlayer"));
        assertFalse(screen.contains("ClientLevel"));
        assertFalse(screen.contains("getSingleplayerServer"));
        assertFalse(screen.contains("hasSingleplayerServer"));
        assertFalse(screen.contains("getConnection()"));

        String factory = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/shell/ClientModLifecycle.java"));
        assertTrue(factory.contains("new AimbientStatusScreen(parent)"));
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
