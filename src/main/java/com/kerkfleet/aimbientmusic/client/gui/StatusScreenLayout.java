package com.kerkfleet.aimbientmusic.client.gui;

/**
 * Pixel layout for {@link AimbientStatusScreen}. Compact spacing keeps every
 * control, including Done, inside a 240-unit viewport (1280x720 at GUI scale 3).
 */
public final class StatusScreenLayout {

    public static final int COMPACT_VIEWPORT_HEIGHT = 240;
    public static final int TITLE_Y = 16;
    public static final int MESSAGE_START_Y = 34;
    public static final int MESSAGE_LINE_HEIGHT = 12;
    public static final int BUTTON_GAP_AFTER_MESSAGES = 0;
    public static final int BUTTON_HEIGHT = 20;
    public static final int BUTTON_PITCH = 21;
    public static final int BUTTON_WIDTH = 220;
    public static final int BUTTON_TEXT_PADDING = 4;
    public static final int BUTTON_COUNT = 7;
    public static final int SPLIT_BUTTON_GAP = 4;
    public static final int SPLIT_BUTTON_WIDTH = (BUTTON_WIDTH - SPLIT_BUTTON_GAP) / 2;
    public static final int GENERATION_FREQUENCY_BUTTON_INDEX = 2;
    public static final int COMBAT_INTENSITY_BUTTON_INDEX = 3;
    public static final int YIELD_BUTTON_INDEX = 4;
    public static final int CONFIG_FOLDER_BUTTON_INDEX = 5;
    public static final int ACCOUNT_BUTTON_INDEX = CONFIG_FOLDER_BUTTON_INDEX;
    public static final int DONE_BUTTON_INDEX = 6;
    public static final int DOCS_BUTTON_INDEX = DONE_BUTTON_INDEX;
    public static final int MAX_STATUS_MESSAGES = 5;
    public static final String SIGN_IN_LANG_KEY = "aimbientmusic.account.signIn";
    public static final String ACCOUNT_LANG_KEY = "aimbientmusic.account.account";
    public static final String DOCS_LANG_KEY = "aimbientmusic.status.docs";

    private StatusScreenLayout() {
    }

    /**
     * Y of the first cycle button for the given status-line count.
     *
     * @param messageCount number of status lines drawn above the buttons
     * @return top Y of the first button
     */
    public static int buttonStartY(int messageCount) {
        int lines = Math.max(messageCount, 0);
        return MESSAGE_START_Y + lines * MESSAGE_LINE_HEIGHT + BUTTON_GAP_AFTER_MESSAGES;
    }

    /**
     * Top Y of a stacked button.
     *
     * @param messageCount number of status lines
     * @param buttonIndex 0-based index from the first cycle button through Done
     * @return top Y of that button
     */
    public static int buttonY(int messageCount, int buttonIndex) {
        return buttonStartY(messageCount) + buttonIndex * BUTTON_PITCH;
    }

    /**
     * Exclusive bottom Y of the Done button.
     *
     * @param messageCount number of status lines
     * @return Done Y plus button height
     */
    public static int doneBottom(int messageCount) {
        return buttonY(messageCount, DONE_BUTTON_INDEX) + BUTTON_HEIGHT;
    }

    /**
     * Left X of a centered status-screen button.
     *
     * @param screenWidth current GUI width
     * @return left edge of the button
     */
    public static int buttonX(int screenWidth) {
        return screenWidth / 2 - buttonWidth() / 2;
    }

    /**
     * Width of every status-screen button.
     *
     * @return button width in GUI pixels
     */
    public static int buttonWidth() {
        return BUTTON_WIDTH;
    }

    /**
     * Usable label width inside a button after vanilla 2px padding on each side.
     *
     * @return inner text width
     */
    public static int buttonInnerWidth() {
        return buttonWidth() - BUTTON_TEXT_PADDING;
    }

    /**
     * Width of each half of a split button row.
     *
     * @return split button width in GUI pixels
     */
    public static int splitButtonWidth() {
        return SPLIT_BUTTON_WIDTH;
    }

    /**
     * Gap between the two buttons on a split button row.
     *
     * @return gap in GUI pixels
     */
    public static int splitButtonGap() {
        return SPLIT_BUTTON_GAP;
    }

    /**
     * Usable label width inside a split-row button after vanilla padding.
     *
     * @return inner text width
     */
    public static int splitButtonInnerWidth() {
        return splitButtonWidth() - BUTTON_TEXT_PADDING;
    }

    /**
     * Left X of the left half of a split row.
     *
     * @param screenWidth current GUI width
     * @return left edge of the left split button
     */
    public static int splitLeftX(int screenWidth) {
        return buttonX(screenWidth);
    }

    /**
     * Left X of the right half of a split row.
     *
     * @param screenWidth current GUI width
     * @return left edge of the right split button
     */
    public static int splitRightX(int screenWidth) {
        return splitLeftX(screenWidth) + splitButtonWidth() + splitButtonGap();
    }

    /**
     * Lang key for the split-row account button. The label depends only on
     * whether a hosted account token is saved.
     *
     * @param hasSavedToken true when {@code hosted_account_token} is present
     * @return Sign In when signed out, Account when a token is saved
     */
    public static String accountButtonLangKey(boolean hasSavedToken) {
        return hasSavedToken ? ACCOUNT_LANG_KEY : SIGN_IN_LANG_KEY;
    }
}
