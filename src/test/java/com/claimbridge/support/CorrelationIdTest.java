package com.claimbridge.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import java.util.UUID;
import org.apache.camel.Exchange;
import org.apache.camel.impl.DefaultCamelContext;
import org.apache.camel.support.DefaultExchange;
import org.junit.jupiter.api.Test;

class CorrelationIdTest {

    private static final UUID CLAIM_ID = UUID.fromString("ca90a7cb-1b10-4ec6-b359-0ede589aafef");

    @Test
    void keepsCallersCorrelationId() {
        Exchange exchange = exchangeWithHeader("abc-123");

        CorrelationId.apply(exchange);

        assertThat(exchange.getMessage().getHeader(CorrelationId.HEADER)).isEqualTo("abc-123");
    }

    @Test
    void usesClaimIdWhenHeaderIsMissing() {
        Exchange exchange = exchangeWithHeader(null);

        CorrelationId.apply(exchange);

        assertThat(exchange.getMessage().getHeader(CorrelationId.HEADER)).isEqualTo(CLAIM_ID.toString());
    }

    @Test
    void usesClaimIdWhenHeaderIsBlank() {
        Exchange exchange = exchangeWithHeader("  ");

        CorrelationId.apply(exchange);

        assertThat(exchange.getMessage().getHeader(CorrelationId.HEADER)).isEqualTo(CLAIM_ID.toString());
    }

    private static Exchange exchangeWithHeader(String correlationId) {
        Exchange exchange = new DefaultExchange(new DefaultCamelContext());
        exchange.getMessage().setBody(new Claim(CLAIM_ID, ClaimSource.PARTNER_API, "P-1", null, null, null, null, null, null, null, null));
        exchange.getMessage().setHeader(CorrelationId.HEADER, correlationId);
        return exchange;
    }
}
