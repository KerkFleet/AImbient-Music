package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Consent body wraps so each line fits the GUI width at 1280x720 scale 3.
 */
class FreePackConsentBodyWrapTest {

    private static final Path LANG = Path.of(
            "src/main/resources/assets/aimbientmusic/lang/en_us.json");
    private static final Path SCREEN = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/client/gui/FreePackConsentScreen.java");

    @Test
    @DisplayName("Wrapped consent body lines fit the 1280x720 GUI scale 3 screen width")
    void wrappedConsentBodyLinesFitGuiScale3Width() throws Exception {
        String body = langValue("aimbientmusic.consent.body");
        int screenWidth = FreePackConsentLayout.GUI_SCALE_3_WIDTH;

        assertTrue(
                AccountSignInLayout.asciiWidth(body) > screenWidth,
                "unwrapped consent body must overflow GUI scale 3 width " + screenWidth);

        List<String> lines = FreePackConsentLayout.wrap(body, screenWidth);
        assertTrue(lines.size() > 1, "consent body must wrap at GUI scale 3: " + lines);
        for (String line : lines) {
            int width = AccountSignInLayout.asciiWidth(line);
            assertTrue(
                    width <= screenWidth,
                    "wrapped consent line exceeds screen width " + screenWidth + ": " + line);
            assertTrue(
                    width <= FreePackConsentLayout.wrapWidth(screenWidth),
                    "wrapped consent line exceeds wrap width: " + line);
        }
    }

    @Test
    @DisplayName("Consent screen draws the body with font.split wrapped lines")
    void consentScreenUsesFontSplitForBody() throws Exception {
        String screen = Files.readString(SCREEN);

        assertTrue(screen.contains("this.font.split("), screen);
        assertTrue(screen.contains("FreePackConsentLayout.wrapWidth(this.width)"), screen);
        assertTrue(screen.contains("aimbientmusic.consent.body"), screen);
        assertFalse(
                screen.contains("Component.translatable(\"aimbientmusic.consent.body\"),\n"
                        + "                this.width / 2,"),
                "consent body must not be drawn as one unwrapped centered string");
    }

    private static String langValue(String key) throws Exception {
        String json = Files.readString(LANG);
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\": \"([^\"]+)\"").matcher(json);
        assertTrue(matcher.find(), "missing lang key " + key);
        return matcher.group(1);
    }
}
