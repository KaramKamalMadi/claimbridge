package com.claimbridge.policy;

import com.claimbridge.claim.Claim;
import com.claimbridge.claim.Outcome;
import com.claimbridge.claim.Policy;
import com.claimbridge.claim.Reason;
import com.claimbridge.policy.soap.PolicyNotFoundFault;
import java.util.List;
import org.apache.camel.AggregationStrategy;
import org.apache.camel.Exchange;

class PolicyEnrichmentStrategy implements AggregationStrategy {

    @Override
    public Exchange aggregate(Exchange claimExchange, Exchange lookupExchange) {
        Claim claim = claimExchange.getMessage().getBody(Claim.class);
        Exception failure = lookupExchange.getException();
        if (failure instanceof PolicyNotFoundFault) {
            claimExchange.getMessage().setBody(claim.withOutcome(Outcome.rejected(List.of(Reason.UNKNOWN_POLICY))));
        } else if (failure != null) {
            claimExchange.setException(failure);
        } else {
            claimExchange.getMessage().setBody(claim.withPolicy(lookupExchange.getMessage().getBody(Policy.class)));
        }
        return claimExchange;
    }
}
