package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Every account sign-in view fits a 240-unit viewport and 320-unit width.
 */
class AccountSignInScreenLayoutTest {

    private static final Path LANG = Path.of(
            "src/main/resources/assets/aimbientmusic/lang/en_us.json");
    private static final Path SCREEN = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AccountSignInScreen.java");

    @Test
    @DisplayName("Every sign-in view ends at or below 240 and fits width 320")
    void everyViewFitsCompactViewport() throws Exception {
        assertViewFits("signed-out hosted", signedOutWidgets(true, false));
        assertViewFits("signed-out other mode", signedOutWidgets(false, false));
        assertViewFits("signed-out after sign-out", signedOutWidgets(true, true));
        assertViewFits("starting", startingWidgets());
        assertViewFits("authorizing", authorizingWidgets());
        assertViewFits("success", successWidgets(false, ""));
        assertViewFits("success free tier", successWidgets(false, langValue(AccountSignInCopy.TIER_FREE)));
        assertViewFits("success library pass",
                successWidgets(false, langValue(AccountSignInCopy.TIER_LIBRARY_PASS)));
        assertViewFits("save failure", successWidgets(true, ""));
        assertViewFits("failure", failureWidgets());
        assertViewFits("signed-in free", signedInWidgets(AccountSignInCopy.TIER_FREE, false, false));
        assertViewFits("signed-in library pass",
                signedInWidgets(AccountSignInCopy.TIER_LIBRARY_PASS, false, false));
        assertViewFits("signed-in unavailable",
                signedInWidgets(AccountSignInCopy.STATUS_UNAVAILABLE, false, false));
        assertViewFits("signed-in other mode",
                signedInWidgets(AccountSignInCopy.STATUS_UNAVAILABLE, false, true));
        assertViewFits("signed-in invalid token",
                signedInWidgets(AccountSignInCopy.TOKEN_INVALID, true, false));
    }

    @Test
    @DisplayName("Button labels are at most 216 px and BYOK is spelled out")
    void buttonLabelsFitAndByokIsSpelledOut() throws Exception {
        int inner = AccountSignInLayout.buttonInnerWidth();
        assertTrue(inner <= 216);
        for (String key : List.of(
                AccountSignInCopy.START,
                AccountSignInCopy.BACK,
                AccountSignInCopy.CANCEL,
                AccountSignInCopy.DONE,
                AccountSignInCopy.OPEN_BROWSER,
                AccountSignInCopy.COPY_CODE,
                AccountSignInCopy.COPY_LINK,
                AccountSignInCopy.OPEN_ACCOUNT_PAGE,
                AccountSignInCopy.SIGN_IN_AGAIN,
                AccountSignInCopy.SIGN_OUT,
                AccountSignInCopy.SIGN_IN,
                AccountSignInCopy.ACCOUNT)) {
            String label = langValue(key);
            int width = AccountSignInLayout.asciiWidth(label);
            assertTrue(width <= 216, label + " width " + width + " exceeds 216");
            assertTrue(width <= inner, label + " width " + width + " clips inner " + inner);
        }
        String byok = langValue(AccountSignInCopy.SIGNED_OUT_BYOK);
        assertTrue(byok.contains("Bring Your Own Keys (BYOK)"),
                "first signed-out BYOK mention must be spelled out");
        assertFalse(langValue(AccountSignInCopy.SIGNED_OUT_INTRO).contains("BYOK"));
        String screen = Files.readString(SCREEN);
        assertTrue(screen.contains("@OnlyIn(Dist.CLIENT)"));
        assertTrue(screen.contains("AccountSignInCopy.SIGNED_OUT_BYOK"));
        assertTrue(screen.contains("session.open()"));
        assertTrue(screen.contains("hostedAccountSnapshot"));
        assertTrue(screen.contains("AccountSignInCopy.TIER_FREE"));
        assertTrue(screen.contains("AccountSignInCopy.TIER_LIBRARY_PASS"));
        assertTrue(screen.contains("AccountSignInCopy.EXPIRES"));
        assertTrue(screen.contains("Component.translatable(AccountSignInCopy.EXPIRES"));
        assertFalse(screen.contains("minecraft.player"));
        assertFalse(screen.contains("minecraft.level"));
    }

    private static void assertViewFits(String view, List<Widget> widgets) {
        for (Widget widget : widgets) {
            assertTrue(widget.top >= 0, view + " starts above the viewport: " + widget.label);
            assertTrue(widget.bottom <= AccountSignInLayout.COMPACT_VIEWPORT_HEIGHT,
                    view + " bottom " + widget.bottom + " exceeds 240: " + widget.label);
            int width = widget.scaled
                    ? AccountSignInLayout.asciiWidth(widget.label) * AccountSignInLayout.USER_CODE_SCALE
                    : AccountSignInLayout.asciiWidth(widget.label);
            int limit = widget.button ? 216 : AccountSignInLayout.COMPACT_VIEWPORT_WIDTH;
            assertTrue(width <= limit,
                    view + " '" + widget.label + "' width " + width + " exceeds " + limit);
            if (!widget.button) {
                for (String line : AccountSignInLayout.wrap(widget.label)) {
                    assertTrue(AccountSignInLayout.asciiWidth(line)
                                    <= AccountSignInLayout.COMPACT_VIEWPORT_WIDTH,
                            view + " wrapped line exceeds 320: " + line);
                }
            }
        }
    }

    private static List<Widget> signedOutWidgets(boolean hosted, boolean afterSignOut)
            throws Exception {
        String hostedOnly = hosted ? "" : langValue(AccountSignInCopy.HOSTED_ONLY);
        String notice = afterSignOut ? langValue(AccountSignInCopy.SIGNED_OUT) : "";
        List<AccountSignInLayout.PlacedLine> lines = AccountSignInLayout.signedOutLines(
                notice,
                langValue(AccountSignInCopy.SIGNED_OUT_INTRO),
                langValue(AccountSignInCopy.SIGNED_OUT_BYOK),
                langValue(AccountSignInCopy.SIGNED_OUT_BYOK_REST),
                hostedOnly);
        List<Widget> widgets = new ArrayList<>();
        widgets.add(text(langValue(AccountSignInCopy.TITLE), AccountSignInLayout.TITLE_Y));
        addLines(widgets, lines);
        widgets.add(button(langValue(AccountSignInCopy.START),
                AccountSignInLayout.signedOutStartY(lines)));
        widgets.add(button(langValue(AccountSignInCopy.BACK),
                AccountSignInLayout.signedOutBackY(lines)));
        return widgets;
    }

    private static List<Widget> startingWidgets() throws Exception {
        return List.of(
                text(langValue(AccountSignInCopy.TITLE), AccountSignInLayout.TITLE_Y),
                text(langValue(AccountSignInCopy.STARTING), AccountSignInLayout.STARTING_STATUS_Y),
                button(langValue(AccountSignInCopy.CANCEL), AccountSignInLayout.STARTING_CANCEL_Y));
    }

    private static List<Widget> authorizingWidgets() throws Exception {
        return List.of(
                text(langValue(AccountSignInCopy.ENTER_CODE), AccountSignInLayout.AUTHORIZING_PROMPT_Y),
                new Widget(AccountSignInTestSupport.USER_CODE, AccountSignInLayout.AUTHORIZING_CODE_Y,
                        AccountSignInLayout.userCodeBottom(), false, true),
                text(langValue(AccountSignInCopy.EXPIRES).replace("%s", "15:00"),
                        AccountSignInLayout.AUTHORIZING_EXPIRES_Y),
                text(langValue(AccountSignInCopy.WAITING), AccountSignInLayout.AUTHORIZING_STATUS_Y),
                text(langValue(AccountSignInCopy.POLL_RATE_LIMITED),
                        AccountSignInLayout.AUTHORIZING_STATUS_Y),
                button(langValue(AccountSignInCopy.OPEN_BROWSER),
                        AccountSignInLayout.AUTHORIZING_OPEN_BROWSER_Y),
                button(langValue(AccountSignInCopy.COPY_CODE),
                        AccountSignInLayout.AUTHORIZING_COPY_CODE_Y),
                button(langValue(AccountSignInCopy.COPY_LINK),
                        AccountSignInLayout.AUTHORIZING_COPY_LINK_Y),
                button(langValue(AccountSignInCopy.CANCEL),
                        AccountSignInLayout.AUTHORIZING_CANCEL_Y));
    }

    private static List<Widget> successWidgets(boolean saveFailed, String tier) throws Exception {
        String message = saveFailed
                ? langValue(AccountSignInCopy.SAVE_FAILED)
                : langValue(AccountSignInCopy.SUCCESS);
        String detail = saveFailed ? langValue(AccountSignInCopy.SAVE_FAILED_NOT_WRITABLE) : tier;
        List<AccountSignInLayout.PlacedLine> lines = AccountSignInLayout.successLines(message, detail);
        List<Widget> widgets = new ArrayList<>();
        widgets.add(text(langValue(AccountSignInCopy.TITLE), AccountSignInLayout.TITLE_Y));
        addLines(widgets, lines);
        widgets.add(button(langValue(AccountSignInCopy.DONE), AccountSignInLayout.successDoneY(lines)));
        return widgets;
    }

    private static List<Widget> failureWidgets() throws Exception {
        List<Widget> widgets = new ArrayList<>();
        widgets.add(text(langValue(AccountSignInCopy.TITLE), AccountSignInLayout.TITLE_Y));
        int y = AccountSignInLayout.FAILURE_MESSAGE_Y;
        for (String line : AccountSignInLayout.wrap(langValue(AccountSignInCopy.START_RATE_LIMITED))) {
            widgets.add(text(line, y));
            y += AccountSignInLayout.LINE_HEIGHT;
        }
        widgets.add(button(langValue(AccountSignInCopy.START), AccountSignInLayout.FAILURE_START_Y));
        widgets.add(button(langValue(AccountSignInCopy.BACK), AccountSignInLayout.FAILURE_BACK_Y));
        return widgets;
    }

    private static List<Widget> signedInWidgets(String statusKey, boolean tokenInvalid, boolean otherMode)
            throws Exception {
        String status = langValue(statusKey);
        String hostedOnly = otherMode ? langValue(AccountSignInCopy.HOSTED_ONLY) : "";
        AccountSignInLayout.SignedInLayout layout = AccountSignInLayout.signedIn(
                langValue(AccountSignInCopy.LINKED),
                status,
                langValue(AccountSignInCopy.ACCOUNT_PAGE_HELP),
                hostedOnly,
                tokenInvalid);
        List<Widget> widgets = new ArrayList<>();
        widgets.add(text(langValue(AccountSignInCopy.TITLE), AccountSignInLayout.TITLE_Y));
        addLines(widgets, layout.lines());
        widgets.add(button(langValue(AccountSignInCopy.OPEN_ACCOUNT_PAGE), layout.openAccountY()));
        addLines(widgets, layout.helpLines());
        if (tokenInvalid) {
            widgets.add(button(langValue(AccountSignInCopy.SIGN_IN_AGAIN), layout.signInAgainY()));
        }
        widgets.add(button(langValue(AccountSignInCopy.SIGN_OUT), layout.signOutY()));
        widgets.add(button(langValue(AccountSignInCopy.BACK), layout.backY()));
        return widgets;
    }

    private static void addLines(List<Widget> widgets, List<AccountSignInLayout.PlacedLine> lines) {
        for (AccountSignInLayout.PlacedLine line : lines) {
            widgets.add(text(line.text(), line.y()));
        }
    }

    private static Widget text(String label, int y) {
        return new Widget(label, y, AccountSignInLayout.textBottom(y), false, false);
    }

    private static Widget button(String label, int y) {
        return new Widget(label, y, AccountSignInLayout.buttonBottom(y), true, false);
    }

    private static String langValue(String key) throws Exception {
        String json = Files.readString(LANG);
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\": \"([^\"]+)\"").matcher(json);
        assertTrue(matcher.find(), "missing lang key " + key);
        return matcher.group(1);
    }

    private record Widget(String label, int top, int bottom, boolean button, boolean scaled) {
    }
}
