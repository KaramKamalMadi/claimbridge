package com.claimbridge.intake.batch;

import static org.assertj.core.api.Assertions.assertThat;

import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import com.claimbridge.claim.Outcome;
import com.claimbridge.claim.Reason;
import com.claimbridge.duplicate.DuplicateCheckRoutes;
import com.claimbridge.outcome.ClaimPublisherRoutes;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.apache.camel.Exchange;
import org.apache.camel.impl.DefaultCamelContext;
import org.apache.camel.support.DefaultExchange;
import org.junit.jupiter.api.Test;

class OutcomeCountStrategyTest {

    private final DefaultCamelContext context = new DefaultCamelContext();
    private final OutcomeCountStrategy strategy = new OutcomeCountStrategy();

    @Test
    void countsEveryRowByItsFinalOutcome() {
        Exchange result = null;
        result = strategy.aggregate(result, row(Outcome.accepted(), e -> { }));
        result = strategy.aggregate(result, row(Outcome.review(List.of(Reason.LATE_REPORT)), e -> { }));
        result = strategy.aggregate(result, row(Outcome.rejected(List.of(Reason.MISSING_AMOUNT)), e -> { }));
        result = strategy.aggregate(result, row(null, e -> e.setProperty(DuplicateCheckRoutes.DUPLICATE_OF, UUID.randomUUID())));
        result = strategy.aggregate(result, row(Outcome.accepted(), e -> e.setProperty(ClaimPublisherRoutes.DEAD_LETTERED, true)));

        assertThat(result.getMessage().getBody(BatchCounts.class)).isEqualTo(new BatchCounts(5, 1, 1, 1, 1, 1));
    }

    @Test
    void keepsTheExceptionOfARowThatFailed() {
        IllegalStateException failure = new IllegalStateException("database down");

        Exchange result = strategy.aggregate(strategy.aggregate(null, row(Outcome.accepted(), e -> { })),
                row(null, e -> e.setException(failure)));

        assertThat(result.getException()).isSameAs(failure);
    }

    private Exchange row(Outcome outcome, Consumer<Exchange> customizer) {
        Exchange exchange = new DefaultExchange(context);
        exchange.getMessage().setBody(new Claim(UUID.randomUUID(), ClaimSource.BROKER_FILE, "B-1", "POL-12345678",
                null, null, null, null, null, null, outcome));
        customizer.accept(exchange);
        return exchange;
    }
}
