package com.kerkfleet.aimbientmusic.remote.hosted;

/**
 * Player-facing device-flow status text. Callers may map these to lang keys.
 */
public final class DeviceFlowMessages {

    public static final String CONTACTING = "Contacting the hosted service...";
    public static final String WAITING = "Waiting for approval in browser...";
    public static final String SLOWING_DOWN = "Slowing down...";
    public static final String POLL_RATE_LIMITED = "Too many attempts. Trying again shortly...";
    public static final String START_RATE_LIMITED = "Too many sign-in attempts. Try again later.";
    public static final String EXPIRED = "The code expired. Start sign-in again.";
    public static final String DENIED = "Sign-in was denied in the browser.";
    public static final String UNREACHABLE = "Could not reach the hosted service.";
    public static final String GENERIC_ERROR = "Could not reach the hosted service.";
    public static final String LINK_UNVERIFIED = "The sign-in link could not be verified.";

    private DeviceFlowMessages() {
    }
}
