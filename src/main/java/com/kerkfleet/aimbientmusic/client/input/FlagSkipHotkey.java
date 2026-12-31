package com.kerkfleet.aimbientmusic.client.input;

import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.MusicSystemManager.FlagSkipResult;
import com.kerkfleet.aimbientmusic.client.input.ToggleHotkey.ActionbarSink;

/**
 * In-world F7 Flag &amp; Skip. One {@code consumeClick} is one action. A screen
 * or a missing world ignores the press. The rapid-press guard beats the
 * nothing-playing toast.
 */
public final class FlagSkipHotkey {

    public static final String TOAST_FLAGGED = "aimbientmusic.toast.flagged";
    public static final String TOAST_NOTHING = "aimbientmusic.toast.flagNothing";
    public static final String TOAST_WAIT = "aimbientmusic.toast.flagWait";
    public static final String TOAST_ALL_FLAGGED = "aimbientmusic.toast.allFlagged";

    private FlagSkipHotkey() {
    }

    /**
     * Applies one flag-and-skip press when the click, world, and screen guards
     * pass.
     *
     * @param clicked    true when {@code consumeClick} reported a press
     * @param inWorld    true when a player and level are present
     * @param screenOpen true when any screen is open
     * @param manager    music system, or null
     * @param actionbar  actionbar sink, or null
     * @return true when the press flagged and skipped a playing track
     */
    public static boolean handle(
            boolean clicked,
            boolean inWorld,
            boolean screenOpen,
            MusicSystemManager manager,
            ActionbarSink actionbar) {
        if (!clicked || !inWorld || screenOpen || manager == null || !manager.isInitialized()) {
            return false;
        }
        FlagSkipResult result = manager.flagAndSkip();
        String toast = toastKey(result);
        if (actionbar != null && toast != null) {
            actionbar.show(toast);
        }
        return result == FlagSkipResult.FLAGGED;
    }

    static String toastKey(FlagSkipResult result) {
        if (result == FlagSkipResult.WAIT) {
            return TOAST_WAIT;
        }
        if (result == FlagSkipResult.NOTHING) {
            return TOAST_NOTHING;
        }
        if (result == FlagSkipResult.FLAGGED) {
            return TOAST_FLAGGED;
        }
        return null;
    }
}
