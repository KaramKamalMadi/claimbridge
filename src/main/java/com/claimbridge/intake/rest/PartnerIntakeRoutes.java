package com.claimbridge.intake.rest;

import static org.apache.camel.builder.PredicateBuilder.not;

import com.claimbridge.claim.Claim;
import com.claimbridge.duplicate.ClaimInProgressException;
import com.claimbridge.duplicate.DuplicateCheckRoutes;
import com.claimbridge.outcome.EventNotPublishedException;
import com.claimbridge.support.CorrelationId;
import java.util.Map;
import java.util.UUID;
import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.Message;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.model.rest.RestBindingMode;
import org.apache.camel.model.rest.RestParamType;
import org.springframework.stereotype.Component;

@Component
public class PartnerIntakeRoutes extends RouteBuilder {

    @Override
    public void configure() {
        restConfiguration()
                .component("platform-http")
                .bindingMode(RestBindingMode.json)
                .clientRequestValidation(true)
                .apiContextPath("/api-doc")
                .apiProperty("api.title", "claimbridge partner API")
                .apiProperty("api.version", "1");

        rest("/claims")
                .post()
                    .description("Report a claim")
                    .consumes("application/json")
                    .produces("application/json")
                    .type(PartnerClaimRequest.class)
                    .outType(ClaimReceipt.class)
                    .param().name(CorrelationId.HEADER).type(RestParamType.header)
                        .required(false).description("Caller's correlation ID; generated if missing").endParam()
                    .responseMessage().code(202).message("Claim received").endResponseMessage()
                    .responseMessage().code(200).message("Claim was already received; receipt of the first delivery").endResponseMessage()
                    .responseMessage().code(409).message("The same claim is still being processed; retry after the given seconds").endResponseMessage()
                    .responseMessage().code(503).message("The claim could not be processed right now; retry after the given seconds").endResponseMessage()
                    .responseMessage().code(400).message("Body missing, not valid JSON, a field has the wrong type, or the claim is invalid").endResponseMessage()
                    .to("direct:partner-api");

        from("direct:partner-api").routeId("partner-api")
                .onException(ClaimInProgressException.class)
                    .handled(true)
                    .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(409))
                    .setHeader("Retry-After", constant(5))
                    .setBody(constant(Map.of("error", "Claim is still being processed; retry later")))
                .end()
                .onException(EventNotPublishedException.class)
                    .handled(true)
                    .log(LoggingLevel.WARN, "${exception.message}")
                    .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(503))
                    .setHeader("Retry-After", constant(30))
                    .setBody(constant(Map.of("error", "Claim could not be processed right now; retry later")))
                .end()
                .removeHeaders("*", CorrelationId.HEADER)
                .choice()
                    .when(not(body().isInstanceOf(PartnerClaimRequest.class)))
                        .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(400))
                        .setBody(constant(Map.of("error", "Request body is missing")))
                    .otherwise()
                        .to("direct:partner-intake")
                        .process(PartnerIntakeRoutes::toResponse)
                .end();

        from("direct:partner-intake").routeId("partner-intake")
                .errorHandler(noErrorHandler())
                .bean(PartnerClaimMapper.class, "toClaim")
                .process(CorrelationId::apply)
                .log("Received claim ${body.claimId} from partner, reference ${body.externalReference}")
                .to("direct:validation");
    }

    private static void toResponse(Exchange exchange) {
        Message message = exchange.getMessage();
        Claim claim = message.getBody(Claim.class);
        UUID firstClaimId = exchange.getProperty(DuplicateCheckRoutes.DUPLICATE_OF, UUID.class);
        if (firstClaimId != null) {
            message.setBody(new ClaimReceipt(firstClaimId, message.getHeader(CorrelationId.HEADER, String.class)));
            message.setHeader(Exchange.HTTP_RESPONSE_CODE, 200);
        } else if (claim.isRejected()) {
            message.setBody(new ClaimRejection("Claim is invalid", claim.claimId(), claim.outcome().reasons()));
            message.setHeader(Exchange.HTTP_RESPONSE_CODE, 400);
        } else {
            message.setBody(new ClaimReceipt(claim.claimId(), message.getHeader(CorrelationId.HEADER, String.class)));
            message.setHeader(Exchange.HTTP_RESPONSE_CODE, 202);
        }
    }
}
