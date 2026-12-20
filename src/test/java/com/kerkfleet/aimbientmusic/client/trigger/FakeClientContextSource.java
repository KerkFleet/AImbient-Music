package com.kerkfleet.aimbientmusic.client.trigger;

/**
 * Fake observation source for adapter tests.
 */
final class FakeClientContextSource implements ClientContextSource {

    private RawClientObservation observation = RawClientObservation.unavailable();

    void setObservation(RawClientObservation observation) {
        this.observation = observation;
    }

    @Override
    public boolean playerAndLevelPresent() {
        return observation != null && observation.playerAndLevelPresent();
    }

    @Override
    public RawClientObservation read() {
        return observation;
    }
}
