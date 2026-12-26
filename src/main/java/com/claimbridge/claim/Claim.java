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
        String description) {
}
