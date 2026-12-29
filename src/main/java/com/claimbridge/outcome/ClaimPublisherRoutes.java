package com.claimbridge.outcome;

import com.claimbridge.support.CorrelationId;
import org.apache.camel.builder.AggregationStrategies;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.component.kafka.KafkaConstants;
import org.apache.camel.model.dataformat.JsonLibrary;
import org.springframework.stereotype.Component;

@Component
public class ClaimPublisherRoutes extends RouteBuilder {

    private static final String TOPIC = "claimbridge.topic";

    private final EventProperties events;

    public ClaimPublisherRoutes(EventProperties events) {
        this.events = events;
    }

    @Override
    public void configure() {
        from("direct:publish").routeId("claim-publisher")
                .errorHandler(noErrorHandler())
                .enrich("direct:claim-event", AggregationStrategies.useOriginal(true), true)
                .log("Claim ${body.claimId} ${body.outcome.decision} ${body.outcome.reasons}");

        from("direct:claim-event").routeId("claim-event")
                .errorHandler(noErrorHandler())
                .setHeader(KafkaConstants.KEY, simple("${body.claimId}"))
                .setProperty(TOPIC, method(events, "topicFor"))
                .marshal().json(JsonLibrary.Jackson)
                .removeHeaders("*", CorrelationId.HEADER, KafkaConstants.KEY)
                .toD("kafka:${exchangeProperty." + TOPIC + "}");
    }
}
