package com.kerkfleet.aimbientmusic.remote.hosted;

/**
 * Device-flow session states for hosted account sign-in.
 */
public enum DeviceFlowState {
    IDLE,
    STARTING,
    AUTHORIZING,
    SAVING,
    EXPIRED,
    DENIED,
    ERROR,
    CANCELLED
}
