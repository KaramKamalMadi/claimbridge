package com.claimbridge.duplicate;

import java.time.Clock;
import org.springframework.stereotype.Component;

@Component
public class ClaimKeyCleanup {

    private final ClaimKeyRepository claimKeys;
    private final DuplicateCheckProperties properties;
    private final Clock clock;

    public ClaimKeyCleanup(ClaimKeyRepository claimKeys, DuplicateCheckProperties properties, Clock clock) {
        this.claimKeys = claimKeys;
        this.properties = properties;
        this.clock = clock;
    }

    public int deleteExpiredKeys() {
        return claimKeys.deleteReceivedBefore(clock.instant().minus(properties.retention()));
    }
}
