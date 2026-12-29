package com.claimbridge.claim;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClaimRouterTest {

    private static final Instant REPORTED_AT = Instant.parse("2026-12-27T09:00:00Z");

    private final ClaimRouter router = new ClaimRouter(
            new RoutingProperties(new BigDecimal("2000"), Duration.ofDays(30)), Clock.system(ZoneId.of("Europe/Berlin")));

    @Test
    void smallTimelyClaimIsAccepted() {
        assertThat(router.route(claim("1250.00", 10)).outcome()).isEqualTo(Outcome.accepted());
    }

    @Test
    void amountAtTheLimitIsAccepted() {
        assertThat(router.route(claim("2000.00", 10)).outcome()).isEqualTo(Outcome.accepted());
    }

    @Test
    void amountAboveTheLimitGoesToReview() {
        assertThat(router.route(claim("2000.01", 10)).outcome())
                .isEqualTo(Outcome.review(List.of(Reason.AMOUNT_ABOVE_LIMIT)));
    }

    @Test
    void reportAfterExactly30DaysIsAccepted() {
        assertThat(router.route(claim("100.00", 30)).outcome()).isEqualTo(Outcome.accepted());
    }

    @Test
    void reportAfter31DaysGoesToReview() {
        assertThat(router.route(claim("100.00", 31)).outcome())
                .isEqualTo(Outcome.review(List.of(Reason.LATE_REPORT)));
    }

    @Test
    void bothReasonsAreReported() {
        assertThat(router.route(claim("5000.00", 60)).outcome())
                .isEqualTo(Outcome.review(List.of(Reason.AMOUNT_ABOVE_LIMIT, Reason.LATE_REPORT)));
    }

    @Test
    void keepsTheReviewReasonOfAPendingPolicyCheck() {
        Claim claim = claim("5000.00", 10).withOutcome(Outcome.review(List.of(Reason.POLICY_CHECK_PENDING)));

        assertThat(router.route(claim).outcome())
                .isEqualTo(Outcome.review(List.of(Reason.POLICY_CHECK_PENDING, Reason.AMOUNT_ABOVE_LIMIT)));
    }

    @Test
    void lossOutsideTheCoveragePeriodIsRejected() {
        Claim claim = claim("5000.00", 60).withPolicy(policyEndingOn(LocalDate.of(2020, 12, 31)));

        assertThat(router.route(claim).outcome()).isEqualTo(Outcome.rejected(List.of(Reason.POLICY_NOT_ACTIVE)));
    }

    @Test
    void lossInsideTheCoveragePeriodIsDecidedByTheOtherRules() {
        Claim claim = claim("100.00", 5).withPolicy(policyEndingOn(null));

        assertThat(router.route(claim).outcome()).isEqualTo(Outcome.accepted());
    }

    private static Policy policyEndingOn(LocalDate end) {
        return new Policy("POL-12345678", "Erika Mustermann", "Hausrat", PolicyStatus.ACTIVE, LocalDate.of(2020, 1, 1), end);
    }

    private static Claim claim(String amount, int daysBeforeReport) {
        LocalDate reportDay = LocalDate.ofInstant(REPORTED_AT, ZoneId.of("Europe/Berlin"));
        return new Claim(UUID.randomUUID(), ClaimSource.PARTNER_API, "P-1", "POL-12345678",
                reportDay.minusDays(daysBeforeReport), REPORTED_AT, LossType.WATER,
                new Money(new BigDecimal(amount), "EUR"), "Burst pipe", null, null);
    }
}
