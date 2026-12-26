package com.claimbridge.intake.rest;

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
import org.junit.jupiter.api.Test;

class PartnerClaimMapperTest {

    private static final Instant NOW = Instant.parse("2026-12-26T10:15:30Z");

    private final PartnerClaimMapper mapper = new PartnerClaimMapper(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void mapsAllFields() {
        Claim claim = mapper.toClaim(request("water", new PartnerClaimRequest.Amount(new BigDecimal("1250.00"), "EUR")));

        assertThat(claim.claimId()).isNotNull();
        assertThat(claim.source()).isEqualTo(ClaimSource.PARTNER_API);
        assertThat(claim.externalReference()).isEqualTo("P-2026-0001");
        assertThat(claim.policyNumber()).isEqualTo("POL-12345678");
        assertThat(claim.lossDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(claim.lossType()).isEqualTo(LossType.WATER);
        assertThat(claim.claimedAmount()).isEqualTo(new Money(new BigDecimal("1250.00"), "EUR"));
        assertThat(claim.description()).isEqualTo("Burst pipe in the kitchen");
    }

    @Test
    void mapsCategoryCaseInsensitively() {
        assertThat(mapper.toClaim(request("Water", null)).lossType()).isEqualTo(LossType.WATER);
        assertThat(mapper.toClaim(request("GLASS", null)).lossType()).isEqualTo(LossType.GLASS);
    }

    @Test
    void mapsUnknownCategoryToNull() {
        assertThat(mapper.toClaim(request("flood", null)).lossType()).isNull();
        assertThat(mapper.toClaim(request(null, null)).lossType()).isNull();
    }

    @Test
    void mapsMissingAmountToNull() {
        assertThat(mapper.toClaim(request("fire", null)).claimedAmount()).isNull();
    }

    @Test
    void assignsNewClaimIdEachTime() {
        PartnerClaimRequest request = request("fire", null);

        assertThat(mapper.toClaim(request).claimId()).isNotEqualTo(mapper.toClaim(request).claimId());
    }

    @Test
    void setsReportedAtFromClock() {
        assertThat(mapper.toClaim(request("fire", null)).reportedAt()).isEqualTo(NOW);
    }

    private static PartnerClaimRequest request(String category, PartnerClaimRequest.Amount amount) {
        return new PartnerClaimRequest("P-2026-0001", "POL-12345678", LocalDate.of(2026, 12, 1),
                category, amount, "Burst pipe in the kitchen");
    }
}
