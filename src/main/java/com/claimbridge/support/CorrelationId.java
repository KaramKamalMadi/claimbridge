package com.claimbridge.support;

import com.claimbridge.claim.Claim;
import org.apache.camel.Exchange;
import org.apache.camel.Message;

public final class CorrelationId {

    public static final String HEADER = "X-Correlation-Id";

    private CorrelationId() {
    }

    public static void apply(Exchange exchange) {
        Message message = exchange.getMessage();
        String callerId = message.getHeader(HEADER, String.class);
        if (callerId == null || callerId.isBlank()) {
            message.setHeader(HEADER, message.getBody(Claim.class).claimId().toString());
        }
    }
}
