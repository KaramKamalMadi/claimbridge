package com.claimbridge.policycore;

public class UnexpectedPolicyDataException extends RuntimeException {

    public UnexpectedPolicyDataException(String policyNumber, String field) {
        super("PolicyCore returned policy " + policyNumber + " without a valid " + field);
    }
}
