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
        Outcome outcome) {

    public Claim withOutcome(Outcome newOutcome) {
        return new Claim(claimId, source, externalReference, policyNumber, lossDate, reportedAt, lossType,
                claimedAmount, description, newOutcome);
    }

    public Claim withClaimId(UUID newClaimId) {
        return new Claim(newClaimId, source, externalReference, policyNumber, lossDate, reportedAt, lossType,
                claimedAmount, description, outcome);
    }

    public boolean isRejected() {
        return outcome != null && outcome.decision() == Decision.REJECTED;
    }
}
