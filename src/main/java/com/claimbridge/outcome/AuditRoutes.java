package com.claimbridge.outcome;

import com.claimbridge.claim.Claim;
import com.claimbridge.support.CorrelationId;
import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.model.dataformat.JsonLibrary;
import org.springframework.stereotype.Component;

@Component
public class AuditRoutes extends RouteBuilder {

    private static final String CLAIM = "claimbridge.auditedClaim";

    private final ClaimAuditRepository audit;

    public AuditRoutes(ClaimAuditRepository audit) {
        this.audit = audit;
    }

    @Override
    public void configure() {
        from("direct:audit").routeId("audit")
                .onException(Exception.class)
                    .handled(true)
                    .log(LoggingLevel.ERROR, "Audit entry for claim ${exchangeProperty." + CLAIM + ".claimId} "
                            + "could not be written: ${exception.message}")
                .end()
                .setProperty(CLAIM, body())
                .marshal().json(JsonLibrary.Jackson)
                .convertBodyTo(String.class)
                .process(this::store);
    }

    private void store(Exchange exchange) {
        audit.store(exchange.getProperty(CLAIM, Claim.class), exchange.getMessage().getBody(String.class),
                exchange.getMessage().getHeader(CorrelationId.HEADER, String.class));
    }
}
