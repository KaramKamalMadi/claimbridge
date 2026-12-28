package com.claimbridge.claim;

import java.time.LocalDate;

public record Policy(
        String policyNumber,
        String holderName,
        String product,
        PolicyStatus status,
        LocalDate coverageStart,
        LocalDate coverageEnd) {

    public boolean covers(LocalDate lossDate) {
        if (status == PolicyStatus.CANCELLED && coverageEnd == null) {
            return false;
        }
        return !lossDate.isBefore(coverageStart) && (coverageEnd == null || !lossDate.isAfter(coverageEnd));
    }
}
