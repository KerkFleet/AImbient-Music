package com.kerkfleet.aimbientmusic.client.gui;

import java.util.ArrayList;
import java.util.List;

/**
 * Pixel layout for {@link AccountSignInScreen}. Compact spacing keeps every
 * control and text line inside a 240-unit viewport and a 320-unit width.
 */
public final class AccountSignInLayout {

    public static final int COMPACT_VIEWPORT_HEIGHT = 240;
    public static final int COMPACT_VIEWPORT_WIDTH = 320;
    public static final int TITLE_Y = 20;
    public static final int LINE_HEIGHT = 12;
    public static final int FONT_HEIGHT = 9;
    public static final int BUTTON_HEIGHT = 20;
    public static final int BUTTON_WIDTH = 220;
    public static final int BUTTON_TEXT_PADDING = 4;
    public static final int USER_CODE_SCALE = 2;

    public static final int SIGNED_OUT_INTRO_Y = 44;
    public static final int STARTING_STATUS_Y = 56;
    public static final int STARTING_CANCEL_Y = 116;
    public static final int AUTHORIZING_PROMPT_Y = 24;
    public static final int AUTHORIZING_CODE_Y = 40;
    public static final int AUTHORIZING_EXPIRES_Y = 64;
    public static final int AUTHORIZING_STATUS_Y = 78;
    public static final int AUTHORIZING_OPEN_BROWSER_Y = 94;
    public static final int AUTHORIZING_COPY_CODE_Y = 116;
    public static final int AUTHORIZING_COPY_LINK_Y = 138;
    public static final int AUTHORIZING_CANCEL_Y = 160;
    public static final int SUCCESS_MESSAGE_Y = 56;
    public static final int SUCCESS_DONE_Y = 116;
    public static final int FAILURE_MESSAGE_Y = 56;
    public static final int FAILURE_START_Y = 92;
    public static final int FAILURE_BACK_Y = 116;
    public static final int SIGNED_IN_LINKED_Y = 40;
    public static final int SIGNED_IN_STATUS_Y = 52;
    public static final int SIGNED_IN_HOSTED_ONLY_Y = 64;
    public static final int SIGNED_IN_OPEN_ACCOUNT_Y = 88;
    public static final int SIGNED_IN_HELP_Y = 112;

    private AccountSignInLayout() {
    }

    /**
     * Left X of a centered sign-in button.
     *
     * @param screenWidth current GUI width
     * @return left edge of the button
     */
    public static int buttonX(int screenWidth) {
        return screenWidth / 2 - BUTTON_WIDTH / 2;
    }

    /**
     * Usable label width inside a button after vanilla 2px padding on each side.
     *
     * @return inner text width
     */
    public static int buttonInnerWidth() {
        return BUTTON_WIDTH - BUTTON_TEXT_PADDING;
    }

    /**
     * Exclusive bottom of a text line drawn at {@code y}.
     *
     * @param y top of the line
     * @return bottom Y
     */
    public static int textBottom(int y) {
        return y + FONT_HEIGHT;
    }

    /**
     * Exclusive bottom of a 2x user-code line.
     *
     * @return bottom Y
     */
    public static int userCodeBottom() {
        return AUTHORIZING_CODE_Y + FONT_HEIGHT * USER_CODE_SCALE;
    }

    /**
     * Exclusive bottom of a button whose top is {@code y}.
     *
     * @param y top of the button
     * @return bottom Y
     */
    public static int buttonBottom(int y) {
        return y + BUTTON_HEIGHT;
    }

    /**
     * Signed-out intro, BYOK, and optional hosted-only lines with wrap.
     *
     * @param intro signed-out intro sentence
     * @param byok first BYOK line
     * @param byokRest second BYOK line
     * @param hostedOnly hosted-only notice, or empty
     * @return wrapped lines in draw order
     */
    public static List<PlacedLine> signedOutLines(
            String intro, String byok, String byokRest, String hostedOnly) {
        return signedOutLines("", intro, byok, byokRest, hostedOnly);
    }

    /**
     * Signed-out intro, BYOK, optional hosted-only lines, and an optional
     * "Signed out" notice after a completed sign-out.
     *
     * @param notice signed-out notice, or empty
     * @param intro signed-out intro sentence
     * @param byok first BYOK line
     * @param byokRest second BYOK line
     * @param hostedOnly hosted-only notice, or empty
     * @return wrapped lines in draw order
     */
    public static List<PlacedLine> signedOutLines(
            String notice, String intro, String byok, String byokRest, String hostedOnly) {
        List<PlacedLine> lines = new ArrayList<>();
        int y = SIGNED_OUT_INTRO_Y;
        if (notice != null && !notice.isBlank()) {
            lines.add(new PlacedLine(notice, y));
            y += LINE_HEIGHT;
        }
        y = addWrapped(lines, intro, y);
        lines.add(new PlacedLine(byok, y));
        y += LINE_HEIGHT;
        lines.add(new PlacedLine(byokRest, y));
        y += LINE_HEIGHT;
        if (hostedOnly != null && !hostedOnly.isBlank()) {
            y = Math.max(y + 2, SIGNED_IN_HOSTED_ONLY_Y + LINE_HEIGHT);
            addWrapped(lines, hostedOnly, y);
        }
        return lines;
    }

    /**
     * Y of Start Sign In on the signed-out view after wrapped copy.
     *
     * @param lines signed-out lines
     * @return button top Y
     */
    public static int signedOutStartY(List<PlacedLine> lines) {
        int last = SIGNED_OUT_INTRO_Y;
        for (PlacedLine line : lines) {
            last = Math.max(last, line.y());
        }
        return Math.max(96, last + LINE_HEIGHT + 8);
    }

    /**
     * Y of Back under Start Sign In on the signed-out view.
     *
     * @param lines signed-out lines
     * @return button top Y
     */
    public static int signedOutBackY(List<PlacedLine> lines) {
        return signedOutStartY(lines) + 24;
    }

    /**
     * Wrapped success or save-failure lines.
     *
     * @param message primary message
     * @param detail optional second message
     * @return placed lines
     */
    public static List<PlacedLine> successLines(String message, String detail) {
        List<PlacedLine> lines = new ArrayList<>();
        int y = addWrapped(lines, message, SUCCESS_MESSAGE_Y);
        if (detail != null && !detail.isBlank()) {
            addWrapped(lines, detail, y);
        }
        return lines;
    }

    /**
     * Done button Y under success copy.
     *
     * @param lines success lines
     * @return button top Y
     */
    public static int successDoneY(List<PlacedLine> lines) {
        int last = SUCCESS_MESSAGE_Y;
        for (PlacedLine line : lines) {
            last = Math.max(last, line.y());
        }
        return Math.max(SUCCESS_DONE_Y, last + LINE_HEIGHT + 8);
    }

    /**
     * Signed-in helper wrap and following button rows.
     *
     * @param help helper sentence
     * @param hostedOnly hosted-only notice, or empty
     * @param tokenInvalid whether Sign In Again is shown
     * @return signed-in geometry
     */
    public static SignedInLayout signedIn(
            String linked, String status, String help, String hostedOnly, boolean tokenInvalid) {
        List<PlacedLine> lines = new ArrayList<>();
        lines.add(new PlacedLine(linked, SIGNED_IN_LINKED_Y));
        lines.add(new PlacedLine(status, SIGNED_IN_STATUS_Y));
        int y = SIGNED_IN_STATUS_Y + LINE_HEIGHT;
        if (hostedOnly != null && !hostedOnly.isBlank()) {
            y = addWrapped(lines, hostedOnly, Math.max(y, SIGNED_IN_HOSTED_ONLY_Y));
        }
        int openAccountY = Math.max(SIGNED_IN_OPEN_ACCOUNT_Y, y + 8);
        int helpY = openAccountY + BUTTON_HEIGHT + 4;
        List<PlacedLine> helpLines = new ArrayList<>();
        int afterHelp = addWrapped(helpLines, help, Math.max(helpY, SIGNED_IN_HELP_Y));
        int firstActionY = afterHelp + 4;
        int signOutY = tokenInvalid ? firstActionY + 24 : firstActionY;
        int backY = signOutY + 24;
        return new SignedInLayout(lines, helpLines, openAccountY, firstActionY, signOutY, backY);
    }

    /**
     * Wraps {@code text} so each line fits {@link #COMPACT_VIEWPORT_WIDTH}.
     *
     * @param text source text
     * @return wrapped lines
     */
    public static List<String> wrap(String text) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return lines;
        }
        String[] words = text.trim().split("\\s+");
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            String candidate = current.length() == 0 ? word : current + " " + word;
            if (asciiWidth(candidate) <= COMPACT_VIEWPORT_WIDTH) {
                current.setLength(0);
                current.append(candidate);
            } else {
                if (current.length() > 0) {
                    lines.add(current.toString());
                }
                current.setLength(0);
                current.append(word);
            }
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    /**
     * Minecraft 1.20.1 default ASCII advances: space is 4, other glyphs are
     * bitmap width plus 1px spacing.
     *
     * @param text text to measure
     * @return width in GUI pixels
     */
    public static int asciiWidth(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            width += asciiAdvance(text.charAt(i));
        }
        return width;
    }

    private static int addWrapped(List<PlacedLine> lines, String text, int startY) {
        int y = startY;
        for (String line : wrap(text)) {
            lines.add(new PlacedLine(line, y));
            y += LINE_HEIGHT;
        }
        return y;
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

    /**
     * One wrapped text line and its top Y.
     *
     * @param text line text
     * @param y top Y
     */
    public record PlacedLine(String text, int y) {
    }

    /**
     * Signed-in view geometry after wrapping helper text.
     *
     * @param lines static signed-in lines
     * @param helpLines wrapped helper lines
     * @param openAccountY Open Account Page top Y
     * @param signInAgainY Sign In Again top Y when the token is invalid
     * @param signOutY Sign Out top Y
     * @param backY Back top Y
     */
    public record SignedInLayout(
            List<PlacedLine> lines,
            List<PlacedLine> helpLines,
            int openAccountY,
            int signInAgainY,
            int signOutY,
            int backY) {

        public SignedInLayout {
            lines = List.copyOf(lines);
            helpLines = List.copyOf(helpLines);
        }
    }
}
