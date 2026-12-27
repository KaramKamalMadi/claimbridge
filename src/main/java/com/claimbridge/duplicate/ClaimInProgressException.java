package com.claimbridge.duplicate;

public class ClaimInProgressException extends RuntimeException {

    public ClaimInProgressException(String key) {
        super("Claim " + key + " is still being processed");
    }
}
