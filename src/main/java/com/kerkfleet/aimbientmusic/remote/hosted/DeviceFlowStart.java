package com.kerkfleet.aimbientmusic.remote.hosted;

import java.util.Objects;

/**
 * Parsed {@code POST /v1/auth/device/start} success body.
 */
public final class DeviceFlowStart {

    private final String deviceCode;
    private final String userCode;
    private final String verificationUri;
    private final String verificationUriComplete;
    private final int intervalSeconds;
    private final int expiresInSeconds;

    DeviceFlowStart(
            String deviceCode,
            String userCode,
            String verificationUri,
            String verificationUriComplete,
            int intervalSeconds,
            int expiresInSeconds) {
        this.deviceCode = Objects.requireNonNull(deviceCode, "deviceCode cannot be null");
        this.userCode = Objects.requireNonNull(userCode, "userCode cannot be null");
        this.verificationUri = Objects.requireNonNull(verificationUri, "verificationUri cannot be null");
        this.verificationUriComplete = Objects.requireNonNull(
                verificationUriComplete, "verificationUriComplete cannot be null");
        this.intervalSeconds = intervalSeconds;
        this.expiresInSeconds = expiresInSeconds;
    }

    String deviceCode() {
        return deviceCode;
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

    public int intervalSeconds() {
        return intervalSeconds;
    }

    public int expiresInSeconds() {
        return expiresInSeconds;
    }

    @Override
    public String toString() {
        return "DeviceFlowStart{userCode=" + userCode
                + ", intervalSeconds=" + intervalSeconds
                + ", expiresInSeconds=" + expiresInSeconds + "}";
    }
}
