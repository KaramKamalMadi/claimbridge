package com.claimbridge.duplicate;

import java.time.Clock;
import org.springframework.stereotype.Component;

@Component
public class ReceivedClaimCleanup {

    private final ReceivedClaimRepository receivedClaims;
    private final DuplicateCheckProperties properties;
    private final Clock clock;

    public ReceivedClaimCleanup(ReceivedClaimRepository receivedClaims, DuplicateCheckProperties properties, Clock clock) {
        this.receivedClaims = receivedClaims;
        this.properties = properties;
        this.clock = clock;
    }

    public int deleteExpired() {
        return receivedClaims.deleteReceivedBefore(clock.instant().minus(properties.retention()));
    }
}
