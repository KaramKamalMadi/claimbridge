package com.claimbridge.claim;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ClaimRouter {

    private final RoutingProperties properties;
    private final Clock clock;

    public ClaimRouter(RoutingProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public Claim route(Claim claim) {
        if (claim.policy() != null && !claim.policy().covers(claim.lossDate())) {
            return claim.withOutcome(Outcome.rejected(List.of(Reason.POLICY_NOT_ACTIVE)));
        }
        List<Reason> reasons = new ArrayList<>(claim.outcome() == null ? List.of() : claim.outcome().reasons());
        if (claim.claimedAmount().amount().compareTo(properties.reviewAmountLimit()) > 0) {
            reasons.add(Reason.AMOUNT_ABOVE_LIMIT);
        }
        LocalDate reportDay = LocalDate.ofInstant(claim.reportedAt(), clock.getZone());
        if (ChronoUnit.DAYS.between(claim.lossDate(), reportDay) > properties.maxReportingDelay().toDays()) {
            reasons.add(Reason.LATE_REPORT);
        }
        return claim.withOutcome(reasons.isEmpty() ? Outcome.accepted() : Outcome.review(reasons));
    }
}
