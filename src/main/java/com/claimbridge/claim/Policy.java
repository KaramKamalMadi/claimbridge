package com.claimbridge.claim;

import java.time.LocalDate;

public record Policy(
        String policyNumber,
        String holderName,
        String product,
        PolicyStatus status,
        LocalDate coverageStart,
        LocalDate coverageEnd) {
}
