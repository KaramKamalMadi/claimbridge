package com.claimbridge.outcome;

import com.claimbridge.claim.Claim;
import com.claimbridge.support.CorrelationId;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.builder.AggregationStrategies;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.component.kafka.KafkaConstants;
import org.apache.camel.model.dataformat.JsonLibrary;
import org.apache.kafka.common.KafkaException;
import org.springframework.stereotype.Component;

@Component
public class ClaimPublisherRoutes extends RouteBuilder {

    public static final String DEAD_LETTERED = "claimbridge.deadLettered";

    private static final String TOPIC = "claimbridge.topic";
    private static final String CLAIM = "claimbridge.deadClaim";

    private final EventProperties events;
    private final DeadLetterRepository deadLetters;
    private final MeterRegistry meters;

    public ClaimPublisherRoutes(EventProperties events, DeadLetterRepository deadLetters, MeterRegistry meters) {
        this.events = events;
        this.deadLetters = deadLetters;
        this.meters = meters;
    }

    @Override
    public void configure() {
        from("direct:publish").routeId("claim-publisher")
                .errorHandler(noErrorHandler())
                .doTry()
                    .enrich("direct:claim-event", AggregationStrategies.useOriginal(true), true)
                .doCatch(KafkaException.class)
                    .process(ClaimPublisherRoutes::notPublished)
                .end()
                .process(this::countPublished)
                .wireTap("direct:audit")
                .log("Claim ${body.claimId} ${body.outcome.decision} ${body.outcome.reasons}");

        from("direct:claim-event").routeId("claim-event")
                .errorHandler(noErrorHandler())
                .setHeader(KafkaConstants.KEY, simple("${body.claimId}"))
                .setProperty(TOPIC, method(events, "topicFor"))
                .marshal().json(JsonLibrary.Jackson)
                .removeHeaders("*", CorrelationId.HEADER, KafkaConstants.KEY)
                .toD("kafka:${exchangeProperty." + TOPIC + "}");

        from("direct:dead-letter").routeId("dead-letter")
                .errorHandler(noErrorHandler())
                .setProperty(CLAIM, body())
                .marshal().json(JsonLibrary.Jackson)
                .convertBodyTo(String.class)
                .process(this::storeDeadLetter)
                .setBody(exchangeProperty(CLAIM))
                .setProperty(DEAD_LETTERED, constant(true))
                .log(LoggingLevel.WARN, "Claim ${body.claimId} stored as dead letter: ${exception.message}");
    }

    private void countPublished(Exchange exchange) {
        meters.counter("claimbridge.claims.published",
                "decision", exchange.getMessage().getBody(Claim.class).outcome().decision().name()).increment();
    }

    private static void notPublished(Exchange exchange) {
        Exception cause = exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
        throw new EventNotPublishedException(exchange.getMessage().getBody(Claim.class).claimId(), cause);
    }

    private void storeDeadLetter(Exchange exchange) {
        deadLetters.store(
                exchange.getProperty(CLAIM, Claim.class),
                exchange.getMessage().getBody(String.class),
                exchange.getMessage().getHeader(CorrelationId.HEADER, String.class),
                exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class));
    }
}
