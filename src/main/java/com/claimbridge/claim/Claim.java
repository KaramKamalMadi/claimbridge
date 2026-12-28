package com.claimbridge.claim;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record Claim(
        UUID claimId,
        ClaimSource source,
        String externalReference,
        String policyNumber,
        LocalDate lossDate,
        Instant reportedAt,
        LossType lossType,
        Money claimedAmount,
        String description,
        Policy policy,
        Outcome outcome) {

    public Claim withOutcome(Outcome newOutcome) {
        return new Claim(claimId, source, externalReference, policyNumber, lossDate, reportedAt, lossType,
                claimedAmount, description, policy, newOutcome);
    }

    public Claim withClaimId(UUID newClaimId) {
        return new Claim(newClaimId, source, externalReference, policyNumber, lossDate, reportedAt, lossType,
                claimedAmount, description, policy, outcome);
    }

    public Claim withPolicy(Policy newPolicy) {
        return new Claim(claimId, source, externalReference, policyNumber, lossDate, reportedAt, lossType,
                claimedAmount, description, newPolicy, outcome);
    }

    public boolean isRejected() {
        return outcome != null && outcome.decision() == Decision.REJECTED;
    }
}
