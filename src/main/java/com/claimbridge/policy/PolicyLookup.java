package com.claimbridge.policy;

import com.claimbridge.claim.Policy;

public record PolicyLookup(Status status, Policy policy) {

    public enum Status { FOUND, NOT_FOUND }

    public static PolicyLookup found(Policy policy) {
        return new PolicyLookup(Status.FOUND, policy);
    }

    public static PolicyLookup notFound() {
        return new PolicyLookup(Status.NOT_FOUND, null);
    }
}
