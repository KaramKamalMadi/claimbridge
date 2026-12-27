package com.claimbridge.intake.batch;

import static org.assertj.core.api.Assertions.assertThat;

import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import com.claimbridge.claim.LossType;
import com.claimbridge.claim.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BrokerCsvMapperTest {

    private static final Instant NOW = Instant.parse("2026-12-27T09:00:00Z");

    private final BrokerCsvMapper mapper = new BrokerCsvMapper(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void mapsAllFields() {
        Claim claim = mapper.toClaim(row());

        assertThat(claim.claimId()).isNotNull();
        assertThat(claim.source()).isEqualTo(ClaimSource.BROKER_FILE);
        assertThat(claim.externalReference()).isEqualTo("B-0815-17");
        assertThat(claim.policyNumber()).isEqualTo("POL-12345678");
        assertThat(claim.lossDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(claim.reportedAt()).isEqualTo(NOW);
        assertThat(claim.lossType()).isEqualTo(LossType.WATER);
        assertThat(claim.claimedAmount()).isEqualTo(new Money(new BigDecimal("1250.50"), "EUR"));
        assertThat(claim.description()).isEqualTo("Rohrbruch in der Küche");
        assertThat(claim.outcome()).isNull();
    }

    @Test
    void mapsGermanLossTypesCaseInsensitively() {
        assertThat(mapper.toClaim(row("loss_type", "Feuer")).lossType()).isEqualTo(LossType.FIRE);
        assertThat(mapper.toClaim(row("loss_type", "STURM")).lossType()).isEqualTo(LossType.STORM);
        assertThat(mapper.toClaim(row("loss_type", "diebstahl")).lossType()).isEqualTo(LossType.THEFT);
        assertThat(mapper.toClaim(row("loss_type", "Glas")).lossType()).isEqualTo(LossType.GLASS);
        assertThat(mapper.toClaim(row("loss_type", "Sonstiges")).lossType()).isEqualTo(LossType.OTHER);
        assertThat(mapper.toClaim(row("loss_type", "Hagel")).lossType()).isNull();
    }

    @Test
    void readsAmountsWithThousandsSeparator() {
        assertThat(mapper.toClaim(row("amount_eur", "12.500,00")).claimedAmount())
                .isEqualTo(new Money(new BigDecimal("12500.00"), "EUR"));
    }

    @Test
    void keepsNegativeAmountsForValidation() {
        assertThat(mapper.toClaim(row("amount_eur", "-50,00")).claimedAmount())
                .isEqualTo(new Money(new BigDecimal("-50.00"), "EUR"));
    }

    @Test
    void unreadableValuesBecomeEmpty() {
        Claim claim = mapper.toClaim(row("loss_date", "2026-12-01", "amount_eur", "abc"));

        assertThat(claim.lossDate()).isNull();
        assertThat(claim.claimedAmount()).isNull();
    }

    @Test
    void blankValuesBecomeEmpty() {
        Claim claim = mapper.toClaim(row("broker_ref", " ", "loss_date", "", "amount_eur", "", "description", ""));

        assertThat(claim.externalReference()).isNull();
        assertThat(claim.lossDate()).isNull();
        assertThat(claim.claimedAmount()).isNull();
        assertThat(claim.description()).isNull();
    }

    @Test
    void trimsValues() {
        assertThat(mapper.toClaim(row("policy_no", " POL-12345678 ")).policyNumber()).isEqualTo("POL-12345678");
    }

    private static Map<String, String> row(String... overrides) {
        Map<String, String> row = new HashMap<>(Map.of(
                "broker_ref", "B-0815-17",
                "policy_no", "POL-12345678",
                "loss_date", "01.12.2026",
                "loss_type", "Leitungswasser",
                "amount_eur", "1250,50",
                "description", "Rohrbruch in der Küche"));
        for (int i = 0; i < overrides.length; i += 2) {
            row.put(overrides[i], overrides[i + 1]);
        }
        return row;
    }
}
