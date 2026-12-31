package com.kerkfleet.aimbientmusic.client.input;

import com.kerkfleet.aimbientmusic.MusicSystemManager;

/**
 * In-world F6 toggle. One {@code consumeClick} is one action. A screen or a
 * missing world ignores the press. Toast text is posted through the actionbar
 * sink so tests can record keys without a Minecraft client.
 */
public final class ToggleHotkey {

    public static final String TOAST_OFF = "aimbientmusic.toast.off";
    public static final String TOAST_ON = "aimbientmusic.toast.on";

    private ToggleHotkey() {
    }

    /**
     * Applies one toggle press when the click, world, and screen guards pass.
     *
     * @param clicked     true when {@code consumeClick} reported a press
     * @param inWorld     true when a player and level are present
     * @param screenOpen  true when any screen is open
     * @param manager     music system, or null
     * @param actionbar   actionbar sink, or null
     * @return true when the press flipped the saved enabled state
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
        boolean enabled = manager.togglePlayerEnabled();
        if (actionbar != null) {
            actionbar.show(enabled ? TOAST_ON : TOAST_OFF);
        }
        return true;
    }

    /**
     * Posts one actionbar line.
     */
    @FunctionalInterface
    public interface ActionbarSink {

        /**
         * Shows the translated actionbar text for {@code langKey}.
         *
         * @param langKey toast translation key
         */
        void show(String langKey);
    }
}
