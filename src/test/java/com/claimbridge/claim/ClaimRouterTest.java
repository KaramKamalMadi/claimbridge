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

    private static Claim claim(String amount, int daysBeforeReport) {
        LocalDate reportDay = LocalDate.ofInstant(REPORTED_AT, ZoneId.of("Europe/Berlin"));
        return new Claim(UUID.randomUUID(), ClaimSource.PARTNER_API, "P-1", "POL-12345678",
                reportDay.minusDays(daysBeforeReport), REPORTED_AT, LossType.WATER,
                new Money(new BigDecimal(amount), "EUR"), "Burst pipe", null);
    }
}
