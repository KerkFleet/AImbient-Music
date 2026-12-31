package com.kerkfleet.aimbientmusic.client.gui;

import java.util.ArrayList;
import java.util.List;

/**
 * Pixel layout for {@link FreePackConsentScreen}. Body copy wraps to the
 * current GUI width so 1280x720 GUI scale 3 does not clip the renamed catalog
 * sentence.
 */
public final class FreePackConsentLayout {

    /** GUI width at 1280x720 with GUI scale 3. */
    public static final int GUI_SCALE_3_WIDTH = 427;

    /** GUI height at 1280x720 with GUI scale 3. */
    public static final int GUI_SCALE_3_HEIGHT = 240;

    public static final int HORIZONTAL_INSET = 8;
    public static final int LINE_HEIGHT = 9;
    public static final int FONT_HEIGHT = 9;
    public static final int HINT_GAP = 4;
    public static final int BUTTON_GAP = 4;
    public static final int BUTTON_HEIGHT = 20;
    public static final int TITLE_OFFSET = -48;
    public static final int BODY_OFFSET = -28;
    public static final int DEFAULT_ACCEPT_OFFSET = 8;

    private FreePackConsentLayout() {
    }

    /**
     * Maximum wrapped line width for {@code screenWidth}.
     *
     * @param screenWidth current GUI width
     * @return wrap width in GUI pixels
     */
    public static int wrapWidth(int screenWidth) {
        return Math.max(1, screenWidth - HORIZONTAL_INSET * 2);
    }

    /**
     * Wraps {@code text} so each line fits {@link #wrapWidth(int)}.
     *
     * @param text source text
     * @param screenWidth current GUI width
     * @return wrapped lines
     */
    public static List<String> wrap(String text, int screenWidth) {
        return wrapToWidth(text, wrapWidth(screenWidth));
    }

    /**
     * Top Y of the consent title.
     *
     * @param screenHeight current GUI height
     * @return title Y
     */
    public static int titleY(int screenHeight) {
        return screenHeight / 2 + TITLE_OFFSET;
    }

    /**
     * Top Y of the first wrapped body line.
     *
     * @param screenHeight current GUI height
     * @return body Y
     */
    public static int bodyY(int screenHeight) {
        return screenHeight / 2 + BODY_OFFSET;
    }

    /**
     * Top Y of the decline hint after {@code bodyLineCount} wrapped body lines.
     *
     * @param screenHeight current GUI height
     * @param bodyLineCount wrapped body line count
     * @return hint Y
     */
    public static int hintY(int screenHeight, int bodyLineCount) {
        int lines = Math.max(1, bodyLineCount);
        return bodyY(screenHeight) + lines * LINE_HEIGHT + HINT_GAP;
    }

    /**
     * Top Y of the Accept button, kept below the decline hint.
     *
     * @param screenHeight current GUI height
     * @param bodyLineCount wrapped body line count
     * @return Accept button Y
     */
    public static int acceptY(int screenHeight, int bodyLineCount) {
        int belowHint = hintY(screenHeight, bodyLineCount) + FONT_HEIGHT + BUTTON_GAP;
        return Math.max(screenHeight / 2 + DEFAULT_ACCEPT_OFFSET, belowHint);
    }

    private static List<String> wrapToWidth(String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return lines;
        }
        String[] words = text.trim().split("\\s+");
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            String candidate = current.length() == 0 ? word : current + " " + word;
            if (AccountSignInLayout.asciiWidth(candidate) <= maxWidth) {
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
}
