package com.kerkfleet.aimbientmusic.remote.hosted;

import java.util.Objects;

/**
 * Parsed {@code POST /v1/auth/device/poll} success body.
 */
public final class DeviceFlowPoll {

    enum Status {
        AUTHORIZATION_PENDING,
        SLOW_DOWN,
        EXPIRED,
        DENIED,
        APPROVED
    }

    private final Status status;
    private final String token;
    private final Integer intervalSeconds;

    DeviceFlowPoll(Status status, String token, Integer intervalSeconds) {
        this.status = Objects.requireNonNull(status, "status cannot be null");
        this.token = token;
        this.intervalSeconds = intervalSeconds;
    }

    Status status() {
        return status;
    }

    String token() {
        return token;
    }

    Integer intervalSeconds() {
        return intervalSeconds;
    }

    @Override
    public String toString() {
        return "DeviceFlowPoll{status=" + status + "}";
    }
}
