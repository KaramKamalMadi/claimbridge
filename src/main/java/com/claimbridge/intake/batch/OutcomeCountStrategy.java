package com.claimbridge.intake.batch;

import com.claimbridge.claim.Claim;
import com.claimbridge.duplicate.DuplicateCheckRoutes;
import com.claimbridge.outcome.ClaimPublisherRoutes;
import org.apache.camel.AggregationStrategy;
import org.apache.camel.Exchange;
import org.apache.camel.support.DefaultExchange;

class OutcomeCountStrategy implements AggregationStrategy {

    @Override
    public Exchange aggregate(Exchange counted, Exchange row) {
        Exchange result = counted == null ? new DefaultExchange(row.getContext()) : counted;
        BatchCounts counts = counted == null ? BatchCounts.none() : counted.getMessage().getBody(BatchCounts.class);
        if (row.getException() != null) {
            result.setException(row.getException());
        } else {
            counts = count(counts, row);
        }
        result.getMessage().setBody(counts);
        return result;
    }

    private static BatchCounts count(BatchCounts counts, Exchange row) {
        if (row.getProperty(DuplicateCheckRoutes.DUPLICATE_OF) != null) {
            return counts.withDuplicate();
        }
        if (row.getProperty(ClaimPublisherRoutes.DEAD_LETTERED, false, Boolean.class)) {
            return counts.withDeadLetter();
        }
        return counts.withDecision(row.getMessage().getBody(Claim.class).outcome().decision());
    }
}
