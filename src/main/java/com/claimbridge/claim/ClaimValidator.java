package com.claimbridge.claim;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class ClaimValidator {

    private static final Pattern POLICY_NUMBER = Pattern.compile("POL-\\d{8}");
    private static final int MAX_DESCRIPTION_LENGTH = 2000;

    private final Clock clock;

    public ClaimValidator(Clock clock) {
        this.clock = clock;
    }

    public Claim validate(Claim claim) {
        List<Reason> reasons = check(claim);
        return reasons.isEmpty() ? claim : claim.withOutcome(Outcome.rejected(reasons));
    }

    public List<Reason> check(Claim claim) {
        List<Reason> reasons = new ArrayList<>();
        if (claim.externalReference() == null || claim.externalReference().isBlank()) {
            reasons.add(Reason.MISSING_REFERENCE);
        }
        if (claim.policyNumber() == null || !POLICY_NUMBER.matcher(claim.policyNumber()).matches()) {
            reasons.add(Reason.INVALID_POLICY_NUMBER);
        }
        if (claim.lossDate() == null) {
            reasons.add(Reason.MISSING_LOSS_DATE);
        } else if (claim.lossDate().isAfter(LocalDate.now(clock))) {
            reasons.add(Reason.LOSS_DATE_IN_FUTURE);
        }
        if (claim.lossType() == null) {
            reasons.add(Reason.MISSING_LOSS_TYPE);
        }
        checkAmount(claim.claimedAmount(), reasons);
        if (claim.description() != null && claim.description().length() > MAX_DESCRIPTION_LENGTH) {
            reasons.add(Reason.DESCRIPTION_TOO_LONG);
        }
        return reasons;
    }

    private static void checkAmount(Money amount, List<Reason> reasons) {
        if (amount == null || amount.amount() == null) {
            reasons.add(Reason.MISSING_AMOUNT);
            return;
        }
        if (amount.amount().compareTo(BigDecimal.ZERO) <= 0) {
            reasons.add(Reason.INVALID_AMOUNT);
        }
        if (!"EUR".equals(amount.currency())) {
            reasons.add(Reason.UNSUPPORTED_CURRENCY);
        }
    }
}
