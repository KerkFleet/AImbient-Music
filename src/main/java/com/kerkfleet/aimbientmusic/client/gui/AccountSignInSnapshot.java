package com.kerkfleet.aimbientmusic.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Immutable sign-in screen view. Secrets never appear in this snapshot.
 */
public final class AccountSignInSnapshot {

    private final AccountSignInView view;
    private final boolean hostedMode;
    private final boolean tokenInvalid;
    private final boolean verificationUrlsValid;
    private final String userCode;
    private final String expiresText;
    private final String statusText;
    private final String failureText;
    private final String saveFailureReason;
    private final List<String> visibleLines;
    private final List<String> buttonLabels;

    AccountSignInSnapshot(
            AccountSignInView view,
            boolean hostedMode,
            boolean tokenInvalid,
            boolean verificationUrlsValid,
            String userCode,
            String expiresText,
            String statusText,
            String failureText,
            String saveFailureReason,
            List<String> visibleLines,
            List<String> buttonLabels) {
        this.view = Objects.requireNonNull(view, "view cannot be null");
        this.hostedMode = hostedMode;
        this.tokenInvalid = tokenInvalid;
        this.verificationUrlsValid = verificationUrlsValid;
        this.userCode = userCode;
        this.expiresText = expiresText == null ? "" : expiresText;
        this.statusText = statusText == null ? "" : statusText;
        this.failureText = failureText == null ? "" : failureText;
        this.saveFailureReason = saveFailureReason == null ? "" : saveFailureReason;
        this.visibleLines = List.copyOf(visibleLines);
        this.buttonLabels = List.copyOf(buttonLabels);
    }

    public AccountSignInView view() {
        return view;
    }

    public boolean hostedMode() {
        return hostedMode;
    }

    public boolean tokenInvalid() {
        return tokenInvalid;
    }

    public boolean verificationUrlsValid() {
        return verificationUrlsValid;
    }

    /**
     * Browser user code shown on the authorizing view. This is not a secret.
     *
     * @return user code, or null
     */
    public String userCode() {
        return userCode;
    }

    public String expiresText() {
        return expiresText;
    }

    public String statusText() {
        return statusText;
    }

    public String failureText() {
        return failureText;
    }

    public String saveFailureReason() {
        return saveFailureReason;
    }

    public List<String> visibleLines() {
        return visibleLines;
    }

    public List<String> buttonLabels() {
        return buttonLabels;
    }

    /**
     * All player-facing screen text, used to prove secrets never appear.
     *
     * @return concatenated UI text
     */
    public String visibleText() {
        List<String> parts = new ArrayList<>();
        parts.addAll(visibleLines);
        parts.addAll(buttonLabels);
        if (userCode != null) {
            parts.add(userCode);
        }
        parts.add(expiresText);
        parts.add(statusText);
        parts.add(failureText);
        parts.add(saveFailureReason);
        return String.join("\n", parts);
    }

    @Override
    public String toString() {
        return "AccountSignInSnapshot{view=" + view
                + ", hostedMode=" + hostedMode
                + ", verificationUrlsValid=" + verificationUrlsValid + "}";
    }
}
