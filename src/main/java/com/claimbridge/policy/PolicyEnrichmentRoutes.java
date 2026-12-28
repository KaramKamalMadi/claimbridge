package com.claimbridge.policy;

import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
public class PolicyEnrichmentRoutes extends RouteBuilder {

    @Override
    public void configure() {
        from("direct:policy-enrichment").routeId("policy-enrichment")
                .errorHandler(noErrorHandler())
                .enrich("direct:policy-lookup", new PolicyEnrichmentStrategy(), true)
                .choice()
                    .when(simple("${body.rejected}"))
                        .to("direct:publish")
                    .otherwise()
                        .to("direct:routing")
                .end();

        from("direct:policy-lookup").routeId("policy-lookup")
                .errorHandler(noErrorHandler())
                .setBody(simple("${body.policyNumber}"))
                .to("cxf:bean:policyCore")
                .bean(PolicyCoreMapper.class, "toPolicy");
    }
}
