package com.claimbridge.intake.rest;

import static com.claimbridge.support.Headers.CORRELATION_ID;
import static org.apache.camel.builder.PredicateBuilder.not;

import com.claimbridge.claim.Claim;
import java.util.Map;
import org.apache.camel.Exchange;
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
                    .param().name(CORRELATION_ID).type(RestParamType.header)
                        .required(false).description("Caller's correlation ID; generated if missing").endParam()
                    .responseMessage().code(202).message("Claim received").endResponseMessage()
                    .responseMessage().code(400).message("Body missing, not valid JSON, or a field has the wrong type").endResponseMessage()
                    .to("direct:partner-api");

        from("direct:partner-api").routeId("partner-api")
                .removeHeaders("*", CORRELATION_ID)
                .choice()
                    .when(not(body().isInstanceOf(PartnerClaimRequest.class)))
                        .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(400))
                        .setBody(constant(Map.of("error", "Request body is missing")))
                    .otherwise()
                        .to("direct:partner-intake")
                        .process(PartnerIntakeRoutes::toReceipt)
                .end();

        from("direct:partner-intake").routeId("partner-intake")
                .bean(PartnerClaimMapper.class, "toClaim")
                .process(PartnerIntakeRoutes::applyCorrelationId)
                .log("Received claim ${body.claimId} from partner, reference ${body.externalReference}");
    }

    private static void toReceipt(Exchange exchange) {
        Message message = exchange.getMessage();
        Claim claim = message.getBody(Claim.class);
        message.setBody(new ClaimReceipt(claim.claimId(), message.getHeader(CORRELATION_ID, String.class)));
        message.setHeader(Exchange.HTTP_RESPONSE_CODE, 202);
    }

    private static void applyCorrelationId(Exchange exchange) {
        Message message = exchange.getMessage();
        String callerId = message.getHeader(CORRELATION_ID, String.class);
        if (callerId == null || callerId.isBlank()) {
            message.setHeader(CORRELATION_ID, message.getBody(Claim.class).claimId().toString());
        }
    }
}
