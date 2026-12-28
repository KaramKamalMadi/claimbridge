package com.claimbridge.intake.rest;

import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import com.claimbridge.claim.LossType;
import com.claimbridge.claim.Money;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class PartnerClaimMapper {

    private final Clock clock;

    public PartnerClaimMapper(Clock clock) {
        this.clock = clock;
    }

    public Claim toClaim(PartnerClaimRequest request) {
        return new Claim(
                UUID.randomUUID(),
                ClaimSource.PARTNER_API,
                request.claimNumber(),
                request.policyNo(),
                request.dateOfLoss(),
                clock.instant(),
                LossType.fromCode(request.category()),
                toMoney(request.amount()),
                request.description(),
                null,
                null);
    }

    private static Money toMoney(PartnerClaimRequest.Amount amount) {
        return amount == null ? null : new Money(amount.value(), amount.currency());
    }
}
