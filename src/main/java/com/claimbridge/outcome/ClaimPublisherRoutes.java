package com.claimbridge.outcome;

import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
public class ClaimPublisherRoutes extends RouteBuilder {

    @Override
    public void configure() {
        from("direct:publish").routeId("claim-publisher")
                .errorHandler(noErrorHandler())
                .log("Claim ${body.claimId} ${body.outcome.decision} ${body.outcome.reasons}");
    }
}
