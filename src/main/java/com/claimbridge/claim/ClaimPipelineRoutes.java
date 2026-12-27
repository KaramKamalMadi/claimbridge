package com.claimbridge.claim;

import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
public class ClaimPipelineRoutes extends RouteBuilder {

    @Override
    public void configure() {
        from("direct:validation").routeId("validation")
                .errorHandler(noErrorHandler())
                .bean(ClaimValidator.class, "validate")
                .choice()
                    .when(simple("${body.rejected}"))
                        .to("direct:publish")
                    .otherwise()
                        .to("direct:duplicate-check")
                .end();

        from("direct:routing").routeId("routing")
                .errorHandler(noErrorHandler())
                .bean(ClaimRouter.class, "route")
                .to("direct:publish");
    }
}
