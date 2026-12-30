package com.claimbridge.policycore;

import com.claimbridge.claim.Claim;
import com.claimbridge.claim.Outcome;
import com.claimbridge.claim.Reason;
import java.util.List;
import org.apache.camel.AggregationStrategy;
import org.apache.camel.Exchange;

class PolicyEnrichmentStrategy implements AggregationStrategy {

    @Override
    public Exchange aggregate(Exchange claimExchange, Exchange lookupExchange) {
        if (lookupExchange.getException() != null) {
            claimExchange.setException(lookupExchange.getException());
            return claimExchange;
        }
        Claim claim = claimExchange.getMessage().getBody(Claim.class);
        PolicyLookup lookup = lookupExchange.getMessage().getBody(PolicyLookup.class);
        Claim enriched = switch (lookup.status()) {
            case FOUND -> claim.withPolicy(lookup.policy());
            case NOT_FOUND -> claim.withOutcome(Outcome.rejected(List.of(Reason.UNKNOWN_POLICY)));
            case UNAVAILABLE -> claim.withOutcome(Outcome.review(List.of(Reason.POLICY_CHECK_PENDING)));
        };
        claimExchange.getMessage().setBody(enriched);
        return claimExchange;
    }
}
