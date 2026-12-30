package com.claimbridge.policycore;

import com.claimbridge.claim.Policy;
import com.claimbridge.policycore.soap.PolicyNotFoundFault;
import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
public class PolicyEnrichmentRoutes extends RouteBuilder {

    private final PolicyCoreProperties policyCore;

    public PolicyEnrichmentRoutes(PolicyCoreProperties policyCore) {
        this.policyCore = policyCore;
    }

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

        PolicyCoreProperties.CircuitBreaker breaker = policyCore.circuitBreaker();
        from("direct:policy-lookup").routeId("policy-lookup")
                .errorHandler(noErrorHandler())
                .circuitBreaker().id("policycore-breaker")
                    .resilience4jConfiguration()
                        .failureRateThreshold(breaker.failureRate())
                        .slidingWindowSize(breaker.slidingWindow())
                        .minimumNumberOfCalls(breaker.minimumCalls())
                        .waitDurationInOpenState(String.valueOf(breaker.openDuration().toMillis()))
                        .permittedNumberOfCallsInHalfOpenState(1)
                    .end()
                    .to("direct:policy-call")
                .onFallback()
                    .log(LoggingLevel.WARN, "PolicyCore unavailable, claim goes to review: ${exception.message}")
                    .setBody(constant(PolicyLookup.unavailable()))
                .end();

        from("direct:policy-call").routeId("policy-call")
                .errorHandler(defaultErrorHandler()
                        .maximumRedeliveries(policyCore.retries())
                        .redeliveryDelay(policyCore.retryDelay().toMillis())
                        .useExponentialBackOff()
                        .retryAttemptedLogLevel(LoggingLevel.WARN)
                        .logStackTrace(false)
                        .logExhausted(false))
                .onException(PolicyNotFoundFault.class)
                    .maximumRedeliveries(0)
                    .handled(true)
                    .setBody(constant(PolicyLookup.notFound()))
                .end()
                .onException(UnexpectedPolicyDataException.class)
                    .maximumRedeliveries(0)
                .end()
                .setBody(simple("${body.policyNumber}"))
                .to("cxf:bean:policyCore")
                .bean(PolicyCoreMapper.class, "toPolicy")
                .process(PolicyEnrichmentRoutes::found);
    }

    private static void found(Exchange exchange) {
        exchange.getMessage().setBody(PolicyLookup.found(exchange.getMessage().getBody(Policy.class)));
    }
}
