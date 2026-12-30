package com.claimbridge.policycore;

import com.claimbridge.claim.Policy;

public record PolicyLookup(Status status, Policy policy) {

    public enum Status { FOUND, NOT_FOUND, UNAVAILABLE }

    public static PolicyLookup found(Policy policy) {
        return new PolicyLookup(Status.FOUND, policy);
    }

    public static PolicyLookup notFound() {
        return new PolicyLookup(Status.NOT_FOUND, null);
    }

    public static PolicyLookup unavailable() {
        return new PolicyLookup(Status.UNAVAILABLE, null);
    }
}
