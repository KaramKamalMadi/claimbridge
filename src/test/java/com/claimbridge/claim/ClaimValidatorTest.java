package com.claimbridge.claim;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class ClaimValidatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);

    private final ClaimValidator validator = new ClaimValidator(
            Clock.fixed(Instant.parse("2026-12-27T09:00:00Z"), ZoneId.of("Europe/Berlin")));

    @Test
    void validClaimHasNoReasons() {
        assertThat(validator.check(valid())).isEmpty();
    }

    @Test
    void validClaimKeepsEmptyOutcome() {
        assertThat(validator.validate(valid()).outcome()).isNull();
    }

    @Test
    void missingReferenceIsRejected() {
        assertThat(validator.check(valid(b -> b.externalReference = " "))).containsExactly(Reason.MISSING_REFERENCE);
    }

    @Test
    void policyNumberMustMatchFormat() {
        assertThat(validator.check(valid(b -> b.policyNumber = "POL-1234"))).containsExactly(Reason.INVALID_POLICY_NUMBER);
        assertThat(validator.check(valid(b -> b.policyNumber = null))).containsExactly(Reason.INVALID_POLICY_NUMBER);
    }

    @Test
    void lossDateIsRequiredAndNotInTheFuture() {
        assertThat(validator.check(valid(b -> b.lossDate = null))).containsExactly(Reason.MISSING_LOSS_DATE);
        assertThat(validator.check(valid(b -> b.lossDate = TODAY.plusDays(1)))).containsExactly(Reason.LOSS_DATE_IN_FUTURE);
        assertThat(validator.check(valid(b -> b.lossDate = TODAY))).isEmpty();
    }

    @Test
    void lossTypeIsRequired() {
        assertThat(validator.check(valid(b -> b.lossType = null))).containsExactly(Reason.MISSING_LOSS_TYPE);
    }

    @Test
    void amountMustBePositiveEuro() {
        assertThat(validator.check(valid(b -> b.amount = null))).containsExactly(Reason.MISSING_AMOUNT);
        assertThat(validator.check(valid(b -> b.amount = new Money(null, "EUR")))).containsExactly(Reason.MISSING_AMOUNT);
        assertThat(validator.check(valid(b -> b.amount = new Money(BigDecimal.ZERO, "EUR")))).containsExactly(Reason.INVALID_AMOUNT);
        assertThat(validator.check(valid(b -> b.amount = new Money(BigDecimal.TEN, "USD")))).containsExactly(Reason.UNSUPPORTED_CURRENCY);
    }

    @Test
    void negativeAmountInForeignCurrencyReportsBothProblems() {
        assertThat(validator.check(valid(b -> b.amount = new Money(new BigDecimal("-10"), "USD"))))
                .containsExactly(Reason.INVALID_AMOUNT, Reason.UNSUPPORTED_CURRENCY);
    }

    @Test
    void descriptionIsLimitedTo2000Characters() {
        assertThat(validator.check(valid(b -> b.description = "x".repeat(2000)))).isEmpty();
        assertThat(validator.check(valid(b -> b.description = "x".repeat(2001)))).containsExactly(Reason.DESCRIPTION_TOO_LONG);
    }

    @Test
    void reportsEveryProblemAtOnce() {
        Claim claim = valid(b -> {
            b.policyNumber = "123";
            b.lossDate = null;
            b.amount = null;
        });

        assertThat(validator.check(claim))
                .containsExactly(Reason.INVALID_POLICY_NUMBER, Reason.MISSING_LOSS_DATE, Reason.MISSING_AMOUNT);
    }

    @Test
    void invalidClaimIsRejectedWithReasons() {
        Claim rejected = validator.validate(valid(b -> b.lossType = null));

        assertThat(rejected.outcome()).isEqualTo(Outcome.rejected(List.of(Reason.MISSING_LOSS_TYPE)));
    }

    private static Claim valid() {
        return valid(b -> { });
    }

    private static Claim valid(Consumer<Fields> change) {
        Fields f = new Fields();
        change.accept(f);
        return new Claim(UUID.randomUUID(), ClaimSource.PARTNER_API, f.externalReference, f.policyNumber, f.lossDate,
                Instant.parse("2026-12-27T08:00:00Z"), f.lossType, f.amount, f.description, null, null);
    }

    private static final class Fields {
        String externalReference = "P-2026-0001";
        String policyNumber = "POL-12345678";
        LocalDate lossDate = LocalDate.of(2026, 12, 1);
        LossType lossType = LossType.WATER;
        Money amount = new Money(new BigDecimal("1250.00"), "EUR");
        String description = "Burst pipe";
    }
}
