package com.claimbridge.intake.rest;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PartnerClaimRequest(
        String claimNumber,
        String policyNo,
        LocalDate dateOfLoss,
        String category,
        Amount amount,
        String description) {

    public record Amount(BigDecimal value, String currency) {
    }
}
