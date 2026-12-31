package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StatusScreenLayoutTest {

    private static final Path LANG = Path.of(
            "src/main/resources/assets/aimbientmusic/lang/en_us.json");

    @Test
    @DisplayName("QA 240-unit viewport keeps every control on screen with unclipped yield text")
    void compactViewportFitsControlsAndYieldLabel() throws Exception {
        int messages = StatusScreenLayout.MAX_STATUS_MESSAGES;
        int height = StatusScreenLayout.COMPACT_VIEWPORT_HEIGHT;

        assertEquals(5, messages);
        for (int index = 0; index < StatusScreenLayout.BUTTON_COUNT; index++) {
            int top = StatusScreenLayout.buttonY(messages, index);
            int bottom = top + StatusScreenLayout.BUTTON_HEIGHT;
            assertTrue(top >= 0, "button " + index + " starts above the viewport");
            assertTrue(bottom <= height,
                    "button " + index + " bottom " + bottom + " exceeds height " + height);
        }
        assertTrue(StatusScreenLayout.doneBottom(messages) <= height,
                "Done must fit inside a 240-unit viewport");
        assertTrue(StatusScreenLayout.doneBottom(3) <= height,
                "Done must also fit when config is missing and only three status lines show");
        assertTrue(StatusScreenLayout.doneBottom(4) <= height,
                "Done must also fit the four ordinary status lines");

        int lastMessageBottom = StatusScreenLayout.MESSAGE_START_Y
                + (messages - 1) * StatusScreenLayout.MESSAGE_LINE_HEIGHT
                + 9;
        assertTrue(StatusScreenLayout.buttonStartY(messages) >= lastMessageBottom,
                "buttons must not overlap status lines");
        assertTrue(StatusScreenLayout.buttonWidth() <= 320,
                "buttons must fit the minimum 320-unit GUI width");

        String yieldOn = langValue("aimbientmusic.status.yield.toggleOn");
        String yieldOff = langValue("aimbientmusic.status.yield.toggleOff");
        int inner = StatusScreenLayout.buttonInnerWidth();
        assertTrue(minecraftAsciiWidth(yieldOn) <= inner,
                "yield on label width " + minecraftAsciiWidth(yieldOn) + " clips inner " + inner);
        assertTrue(minecraftAsciiWidth(yieldOff) <= inner,
                "yield off label width " + minecraftAsciiWidth(yieldOff) + " clips inner " + inner);

        String intensity = langValue("aimbientmusic.status.combatIntensity").replace("%s", "Normal");
        assertTrue(minecraftAsciiWidth(intensity) <= inner,
                "combat intensity label width " + minecraftAsciiWidth(intensity) + " clips inner " + inner);
    }

    @Test
    @DisplayName("Status controls are seven contiguous buttons with no skipped rows")
    void statusControlsUseSevenContiguousButtons() throws Exception {
        assertEquals(7, StatusScreenLayout.BUTTON_COUNT);
        assertEquals(2, StatusScreenLayout.GENERATION_FREQUENCY_BUTTON_INDEX);
        assertEquals(3, StatusScreenLayout.COMBAT_INTENSITY_BUTTON_INDEX);
        assertEquals(4, StatusScreenLayout.YIELD_BUTTON_INDEX);
        assertEquals(5, StatusScreenLayout.CONFIG_FOLDER_BUTTON_INDEX);
        assertEquals(6, StatusScreenLayout.DONE_BUTTON_INDEX);
        assertEquals(StatusScreenLayout.BUTTON_COUNT - 1, StatusScreenLayout.DONE_BUTTON_INDEX);
        assertEquals(StatusScreenLayout.YIELD_BUTTON_INDEX + 1, StatusScreenLayout.CONFIG_FOLDER_BUTTON_INDEX);
        assertEquals(StatusScreenLayout.CONFIG_FOLDER_BUTTON_INDEX + 1, StatusScreenLayout.DONE_BUTTON_INDEX);

        int messages = StatusScreenLayout.MAX_STATUS_MESSAGES;
        for (int index = 1; index < StatusScreenLayout.BUTTON_COUNT; index++) {
            int gap = StatusScreenLayout.buttonY(messages, index)
                    - StatusScreenLayout.buttonY(messages, index - 1);
            assertEquals(StatusScreenLayout.BUTTON_PITCH, gap, "button " + index + " leaves a gap");
        }

        String screen = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AimbientStatusScreen.java"));
        assertEquals(4, countOccurrences(screen, "= cycleButton("));
        assertTrue(screen.contains("GENERATION_FREQUENCY_BUTTON_INDEX"));
        assertTrue(screen.contains("COMBAT_INTENSITY_BUTTON_INDEX"));
        assertTrue(screen.contains("YIELD_BUTTON_INDEX"));
        assertTrue(screen.contains("CONFIG_FOLDER_BUTTON_INDEX"));
        assertTrue(screen.contains("DONE_BUTTON_INDEX"));
        assertFalse(screen.contains("buttonY(messages, 7)"));

        String lang = Files.readString(LANG);
        assertFalse(lang.contains("Style: %s"));
        assertFalse(screen.contains("Interruption"));
        assertFalse(screen.contains("interruptionStyle"));
    }

    @Test
    @DisplayName("Config row splits into two 108-wide buttons with a 4 px gap")
    void configRowSplitsIntoOpenFolderAndAccountButtons() throws Exception {
        assertEquals(7, StatusScreenLayout.BUTTON_COUNT);
        assertEquals(5, StatusScreenLayout.CONFIG_FOLDER_BUTTON_INDEX);
        assertEquals(StatusScreenLayout.CONFIG_FOLDER_BUTTON_INDEX, StatusScreenLayout.ACCOUNT_BUTTON_INDEX);
        assertEquals(108, StatusScreenLayout.splitButtonWidth());
        assertEquals(4, StatusScreenLayout.splitButtonGap());
        assertEquals(104, StatusScreenLayout.splitButtonInnerWidth());
        assertEquals(StatusScreenLayout.BUTTON_WIDTH,
                StatusScreenLayout.splitButtonWidth()
                        + StatusScreenLayout.splitButtonGap()
                        + StatusScreenLayout.splitButtonWidth());

        int screenWidth = 320;
        int leftX = StatusScreenLayout.splitLeftX(screenWidth);
        int rightX = StatusScreenLayout.splitRightX(screenWidth);
        assertEquals(StatusScreenLayout.buttonX(screenWidth), leftX);
        assertEquals(leftX + StatusScreenLayout.splitButtonWidth() + 4, rightX);
        assertEquals(4, rightX - (leftX + StatusScreenLayout.splitButtonWidth()));

        int messages = StatusScreenLayout.MAX_STATUS_MESSAGES;
        int splitY = StatusScreenLayout.buttonY(messages, StatusScreenLayout.CONFIG_FOLDER_BUTTON_INDEX);
        assertEquals(splitY, StatusScreenLayout.buttonY(messages, StatusScreenLayout.ACCOUNT_BUTTON_INDEX));
        assertEquals(240, StatusScreenLayout.doneBottom(5));
        assertTrue(StatusScreenLayout.doneBottom(5) <= StatusScreenLayout.COMPACT_VIEWPORT_HEIGHT);
        assertEquals(228, StatusScreenLayout.doneBottom(4));

        int inner = StatusScreenLayout.splitButtonInnerWidth();
        String openFolder = langValue("aimbientmusic.config.openFolder");
        String signIn = langValue("aimbientmusic.account.signIn");
        String account = langValue("aimbientmusic.account.account");
        assertEquals("Open Config Folder", openFolder);
        assertEquals("Sign In", signIn);
        assertEquals("Account", account);
        assertTrue(minecraftAsciiWidth(openFolder) <= inner,
                "Open Config Folder width " + minecraftAsciiWidth(openFolder) + " clips inner " + inner);
        assertTrue(minecraftAsciiWidth(signIn) <= inner,
                "Sign In width " + minecraftAsciiWidth(signIn) + " clips inner " + inner);
        assertTrue(minecraftAsciiWidth(account) <= inner,
                "Account width " + minecraftAsciiWidth(account) + " clips inner " + inner);

        assertEquals("aimbientmusic.account.signIn", StatusScreenLayout.accountButtonLangKey(false));
        assertEquals("aimbientmusic.account.account", StatusScreenLayout.accountButtonLangKey(true));

        String screen = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AimbientStatusScreen.java"));
        assertTrue(screen.contains("splitLeftX"));
        assertTrue(screen.contains("splitRightX"));
        assertTrue(screen.contains("splitButtonWidth"));
        assertTrue(screen.contains("CONFIG_FOLDER_BUTTON_INDEX"));
        assertTrue(screen.contains("new AccountSignInScreen(this)"));
        assertTrue(screen.contains("CredentialsFile.load"));
        assertTrue(screen.contains("accountButtonLangKey"));
        assertFalse(screen.contains("ConnectionMode"));
        assertFalse(screen.contains("buttonY(messages, 7)"));
        assertEquals(240, StatusScreenLayout.doneBottom(StatusScreenLayout.MAX_STATUS_MESSAGES));
    }

    @Test
    @DisplayName("Done row splits into Docs left and Done right, 108 wide with a 4 px gap")
    void doneRowSplitsIntoDocsAndDoneButtons() throws Exception {
        assertEquals(7, StatusScreenLayout.BUTTON_COUNT);
        assertEquals(6, StatusScreenLayout.DONE_BUTTON_INDEX);
        assertEquals(StatusScreenLayout.DONE_BUTTON_INDEX, StatusScreenLayout.DOCS_BUTTON_INDEX);
        assertEquals(5, StatusScreenLayout.CONFIG_FOLDER_BUTTON_INDEX);
        assertEquals(StatusScreenLayout.CONFIG_FOLDER_BUTTON_INDEX, StatusScreenLayout.ACCOUNT_BUTTON_INDEX);
        assertEquals(108, StatusScreenLayout.splitButtonWidth());
        assertEquals(4, StatusScreenLayout.splitButtonGap());
        assertEquals(104, StatusScreenLayout.splitButtonInnerWidth());
        assertEquals(StatusScreenLayout.BUTTON_WIDTH,
                StatusScreenLayout.splitButtonWidth()
                        + StatusScreenLayout.splitButtonGap()
                        + StatusScreenLayout.splitButtonWidth());
        assertEquals(240, StatusScreenLayout.doneBottom(5));
        assertTrue(StatusScreenLayout.doneBottom(5) <= StatusScreenLayout.COMPACT_VIEWPORT_HEIGHT);

        int screenWidth = 320;
        int leftX = StatusScreenLayout.splitLeftX(screenWidth);
        int rightX = StatusScreenLayout.splitRightX(screenWidth);
        assertEquals(StatusScreenLayout.buttonX(screenWidth), leftX);
        assertEquals(leftX + 108 + 4, rightX);

        int messages = StatusScreenLayout.MAX_STATUS_MESSAGES;
        int docsY = StatusScreenLayout.buttonY(messages, StatusScreenLayout.DOCS_BUTTON_INDEX);
        int doneY = StatusScreenLayout.buttonY(messages, StatusScreenLayout.DONE_BUTTON_INDEX);
        assertEquals(docsY, doneY);
        int folderY = StatusScreenLayout.buttonY(messages, StatusScreenLayout.CONFIG_FOLDER_BUTTON_INDEX);
        assertEquals(StatusScreenLayout.BUTTON_PITCH, docsY - folderY);

        int inner = StatusScreenLayout.splitButtonInnerWidth();
        String docs = langValue("aimbientmusic.status.docs");
        assertEquals("Docs", docs);
        assertEquals("aimbientmusic.status.docs", StatusScreenLayout.DOCS_LANG_KEY);
        assertTrue(minecraftAsciiWidth(docs) <= inner,
                "Docs width " + minecraftAsciiWidth(docs) + " clips inner " + inner);
        assertTrue(minecraftAsciiWidth("Done") <= inner,
                "Done width " + minecraftAsciiWidth("Done") + " clips inner " + inner);

        String screen = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AimbientStatusScreen.java"));
        assertTrue(screen.contains("DOCS_LANG_KEY"));
        assertTrue(screen.contains("DOCS_BUTTON_INDEX") || screen.contains("DONE_BUTTON_INDEX"));
        assertTrue(screen.contains("onOpenDocs"));
        assertTrue(screen.contains("splitLeftX(this.width), doneY"));
        assertTrue(screen.contains("splitRightX(this.width), doneY"));
        assertTrue(screen.contains("CONFIG_FOLDER_BUTTON_INDEX"));
        assertFalse(screen.contains("buttonY(messages, 7)"));
        assertFalse(screen.contains(
                "buttonX, StatusScreenLayout.buttonY(messages, StatusScreenLayout.DONE_BUTTON_INDEX)"));
    }

    @Test
    @DisplayName("Status screen uses the shared layout bounds")
    void screenUsesSharedLayout() throws Exception {
        String screen = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AimbientStatusScreen.java"));
        assertTrue(screen.contains("StatusScreenLayout"),
                "AimbientStatusScreen must place widgets through StatusScreenLayout");
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        int from = 0;
        while (true) {
            int found = text.indexOf(token, from);
            if (found < 0) {
                return count;
            }
            count++;
            from = found + token.length();
        }
    }

    private static String langValue(String key) throws Exception {
        String json = Files.readString(LANG);
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\": \"([^\"]+)\"").matcher(json);
        assertTrue(matcher.find(), "missing lang key " + key);
        return matcher.group(1);
    }

    /**
     * Minecraft 1.20.1 default ASCII advances: space is 4, other glyphs are
     * bitmap width plus 1px spacing. Measured from {@code ascii.png}.
     */
    static int minecraftAsciiWidth(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            width += asciiAdvance(text.charAt(i));
        }
        return width;
    }

    private static int asciiAdvance(char ch) {
        if (ch == ' ') {
            return 4;
        }
        return switch (ch) {
            case '!', '\'', ',', '.', ':', ';', 'i', '|' -> 2;
            case '`', 'l' -> 3;
            case '"', '(', ')', '*', 'I', '[', ']', 't', '{', '}' -> 4;
            case '<', '>', 'f', 'k' -> 5;
            case '@', '~' -> 7;
            default -> 6;
        };
    }
}
