package com.claimbridge.claim;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PolicyTest {

    private static final LocalDate START = LocalDate.of(2020, 1, 1);
    private static final LocalDate END = LocalDate.of(2025, 12, 31);

    @Test
    void coversLossesFromStartToEndInclusive() {
        Policy policy = policy(END);

        assertThat(policy.covers(START)).isTrue();
        assertThat(policy.covers(END)).isTrue();
        assertThat(policy.covers(START.minusDays(1))).isFalse();
        assertThat(policy.covers(END.plusDays(1))).isFalse();
    }

    @Test
    void cancelledPolicyWithoutEndDateCoversNothing() {
        Policy cancelled = new Policy("POL-12345678", "Erika Mustermann", "Hausrat", PolicyStatus.CANCELLED, START, null);

        assertThat(cancelled.covers(START)).isFalse();
    }

    @Test
    void openEndedPolicyCoversEveryLaterLoss() {
        assertThat(policy(null).covers(LocalDate.of(2040, 6, 1))).isTrue();
    }

    private static Policy policy(LocalDate end) {
        return new Policy("POL-12345678", "Erika Mustermann", "Hausrat", PolicyStatus.ACTIVE, START, end);
    }
}
