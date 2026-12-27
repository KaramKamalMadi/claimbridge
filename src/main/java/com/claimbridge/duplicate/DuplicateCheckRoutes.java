package com.claimbridge.duplicate;

import com.claimbridge.claim.Claim;
import org.apache.camel.Exchange;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
public class DuplicateCheckRoutes extends RouteBuilder {

    public static final String DUPLICATE_OF = "claimbridge.duplicateOf";

    private final ClaimKeyRepository claimKeys;

    public DuplicateCheckRoutes(ClaimKeyRepository claimKeys) {
        this.claimKeys = claimKeys;
    }

    public static String keyOf(Claim claim) {
        return claim.source() + ":" + claim.externalReference();
    }

    @Override
    public void configure() {
        from("direct:duplicate-check").routeId("duplicate-check")
                .idempotentConsumer(method(DuplicateCheckRoutes.class, "keyOf"), claimKeys)
                    .skipDuplicate(false)
                    .removeOnFailure(true)
                    .choice()
                        .when(exchangeProperty(Exchange.DUPLICATE_MESSAGE).isEqualTo(true))
                            .process(this::markDuplicate)
                            .log("Claim ${body.source}:${body.externalReference} was already received as "
                                    + "${exchangeProperty." + DUPLICATE_OF + "}; not processed again")
                        .otherwise()
                            .to("direct:routing")
                    .end()
                .end();
    }

    private void markDuplicate(Exchange exchange) {
        Claim claim = exchange.getMessage().getBody(Claim.class);
        exchange.setProperty(DUPLICATE_OF, claimKeys.firstClaimId(keyOf(claim)).orElseThrow());
    }
}
