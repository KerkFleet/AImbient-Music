package com.kerkfleet.aimbientmusic.client.gui;

import java.util.function.Consumer;

/**
 * Hardcoded docs address for the status-screen Docs button. The mod never
 * fetches this URL; the operating system browser opens it after confirm.
 */
public final class DocsLink {

    public static final String URL = "https://aimbientmusic.com/docs";

    private DocsLink() {
    }

    /**
     * Opens {@link #URL} only when the player confirmed the link screen.
     *
     * @param confirmed true when ConfirmLinkScreen reported Yes
     * @param browser receives the docs URL on confirm
     * @return true when the browser opener ran
     */
    public static boolean openIfConfirmed(boolean confirmed, Consumer<String> browser) {
        if (!confirmed || browser == null) {
            return false;
        }
        browser.accept(URL);
        return true;
    }
}
