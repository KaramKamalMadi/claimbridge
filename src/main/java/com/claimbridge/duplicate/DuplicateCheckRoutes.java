package com.claimbridge.duplicate;

import com.claimbridge.claim.Claim;
import com.claimbridge.support.CorrelationId;
import java.util.UUID;
import org.apache.camel.Exchange;
import org.apache.camel.Message;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
public class DuplicateCheckRoutes extends RouteBuilder {

    public static final String DUPLICATE_OF = "claimbridge.duplicateOf";

    private final ReceivedClaimRepository receivedClaims;

    public DuplicateCheckRoutes(ReceivedClaimRepository receivedClaims) {
        this.receivedClaims = receivedClaims;
    }

    public static String keyOf(Claim claim) {
        return claim.source() + ":" + claim.externalReference();
    }

    @Override
    public void configure() {
        from("direct:duplicate-check").routeId("duplicate-check")
                .errorHandler(noErrorHandler())
                .removeProperty(Exchange.DUPLICATE_MESSAGE)
                .removeProperty(DUPLICATE_OF)
                .removeProperty(ReceivedClaimRepository.OWNED_CLAIM_ID)
                .idempotentConsumer(method(DuplicateCheckRoutes.class, "keyOf"), receivedClaims)
                    .skipDuplicate(false)
                    .removeOnFailure(true)
                    .completionEager(true)
                    .choice()
                        .when(exchangeProperty(Exchange.DUPLICATE_MESSAGE).isEqualTo(true))
                            .process(this::handleDuplicate)
                            .log("Claim ${body.source}:${body.externalReference} was already received as "
                                    + "${exchangeProperty." + DUPLICATE_OF + "}; not processed again")
                        .otherwise()
                            .process(DuplicateCheckRoutes::useOwnedClaimId)
                            .to("direct:policy-enrichment")
                            .filter(simple("${body.rejected}"))
                                .process(this::releaseKey)
                            .end()
                    .end()
                .end();

        from("timer:received-claim-cleanup?delay=60000&period=3600000").routeId("received-claim-cleanup")
                .bean(ReceivedClaimCleanup.class, "deleteExpired")
                .log("Deleted ${body} received claims older than the retention period");
    }

    private void handleDuplicate(Exchange exchange) {
        String key = keyOf(exchange.getMessage().getBody(Claim.class));
        ReceivedClaim first = receivedClaims.find(key)
                .filter(ReceivedClaim::confirmed)
                .orElseThrow(() -> new ClaimInProgressException(key));
        exchange.setProperty(DUPLICATE_OF, first.claimId());
    }

    private void releaseKey(Exchange exchange) {
        receivedClaims.release(exchange, keyOf(exchange.getMessage().getBody(Claim.class)));
    }

    private static void useOwnedClaimId(Exchange exchange) {
        Message message = exchange.getMessage();
        Claim claim = message.getBody(Claim.class);
        UUID owned = exchange.getProperty(ReceivedClaimRepository.OWNED_CLAIM_ID, UUID.class);
        if (owned.equals(claim.claimId())) {
            return;
        }
        if (claim.claimId().toString().equals(message.getHeader(CorrelationId.HEADER, String.class))) {
            message.setHeader(CorrelationId.HEADER, owned.toString());
        }
        message.setBody(claim.withClaimId(owned));
    }
}
