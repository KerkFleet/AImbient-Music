package com.kerkfleet.aimbientmusic.remote.hosted;

import java.util.Objects;

/**
 * Immutable device-flow view. {@link #toString()} omits secrets.
 */
public final class DeviceFlowSnapshot {

    private final DeviceFlowState state;
    private final String statusText;
    private final String userCode;
    private final String verificationUri;
    private final String verificationUriComplete;
    private final boolean verificationUrlsValid;
    private final int intervalSeconds;
    private final long remainingMillis;
    private final String token;

    DeviceFlowSnapshot(
            DeviceFlowState state,
            String statusText,
            String userCode,
            String verificationUri,
            String verificationUriComplete,
            boolean verificationUrlsValid,
            int intervalSeconds,
            long remainingMillis,
            String token) {
        this.state = Objects.requireNonNull(state, "state cannot be null");
        this.statusText = statusText == null ? "" : statusText;
        this.userCode = userCode;
        this.verificationUri = verificationUri;
        this.verificationUriComplete = verificationUriComplete;
        this.verificationUrlsValid = verificationUrlsValid;
        this.intervalSeconds = intervalSeconds;
        this.remainingMillis = remainingMillis;
        this.token = token;
    }

    static DeviceFlowSnapshot idle() {
        return new DeviceFlowSnapshot(
                DeviceFlowState.IDLE, "", null, null, null, false, 0, 0L, null);
    }

    public DeviceFlowState state() {
        return state;
    }

    public String statusText() {
        return statusText;
    }

    public String userCode() {
        return userCode;
    }

    public String verificationUri() {
        return verificationUri;
    }

    public String verificationUriComplete() {
        return verificationUriComplete;
    }

    public boolean verificationUrlsValid() {
        return verificationUrlsValid;
    }

    public int intervalSeconds() {
        return intervalSeconds;
    }

    public long remainingMillis() {
        return remainingMillis;
    }

    /**
     * Approved account token, or null. Never log this value.
     *
     * @return token, or null
     */
    public String token() {
        return token;
    }

    @Override
    public String toString() {
        return "DeviceFlowSnapshot{state=" + state
                + ", userCode=" + userCode
                + ", intervalSeconds=" + intervalSeconds
                + ", remainingMillis=" + remainingMillis
                + ", verificationUrlsValid=" + verificationUrlsValid + "}";
    }
}
