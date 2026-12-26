package com.claimbridge.intake.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import java.util.UUID;
import org.apache.camel.CamelContext;
import org.apache.camel.EndpointInject;
import org.apache.camel.builder.AdviceWith;
import org.apache.camel.component.mock.MockEndpoint;
import org.apache.camel.test.spring.junit6.CamelSpringBootTest;
import org.apache.camel.test.spring.junit6.UseAdviceWith;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

@CamelSpringBootTest
@UseAdviceWith
@DirtiesContext
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PartnerIntakeRouteTest {

    private static final String VALID_CLAIM = """
            {"claimNumber":"P-2026-0001","policyNo":"POL-12345678","dateOfLoss":"2026-12-01",
             "category":"water","amount":{"value":1250.00,"currency":"EUR"},
             "description":"Burst pipe in the kitchen"}
            """;

    @Autowired
    CamelContext camelContext;

    @EndpointInject("mock:next")
    MockEndpoint next;

    @LocalServerPort
    int port;

    RestClient client;

    private static boolean advised;

    @BeforeEach
    void setUp() throws Exception {
        if (!advised) {
            AdviceWith.adviceWith(camelContext, "partner-intake", route -> route.weaveAddLast().to("mock:next"));
            advised = true;
        }
        camelContext.start();
        next.reset();
        client = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (request, response) -> { })
                .build();
    }

    @Test
    void acceptsClaimWith202AndReceipt() throws Exception {
        next.expectedMessageCount(1);

        ResponseEntity<ClaimReceipt> response = post(VALID_CLAIM, null, ClaimReceipt.class);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        UUID claimId = response.getBody().claimId();
        next.assertIsSatisfied();
        Claim claim = next.getReceivedExchanges().getFirst().getMessage().getBody(Claim.class);
        assertThat(claim.claimId()).isEqualTo(claimId);
        assertThat(claim.source()).isEqualTo(ClaimSource.PARTNER_API);
        assertThat(claim.externalReference()).isEqualTo("P-2026-0001");
    }

    @Test
    void usesCallerCorrelationId() {
        ResponseEntity<ClaimReceipt> response = post(VALID_CLAIM, "abc-123", ClaimReceipt.class);

        assertThat(response.getHeaders().getFirst("X-Correlation-Id")).isEqualTo("abc-123");
        assertThat(response.getBody().correlationId()).isEqualTo("abc-123");
    }

    @Test
    void generatesCorrelationIdFromClaimId() {
        ResponseEntity<ClaimReceipt> response = post(VALID_CLAIM, null, ClaimReceipt.class);

        String claimId = response.getBody().claimId().toString();
        assertThat(response.getBody().correlationId()).isEqualTo(claimId);
        assertThat(response.getHeaders().getFirst("X-Correlation-Id")).isEqualTo(claimId);
    }

    @Test
    void rejectsMalformedJsonWith400() throws Exception {
        next.expectedMessageCount(0);

        ResponseEntity<String> response = post("{\"claimNumber\": ", null, String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        next.assertIsSatisfied();
    }

    @Test
    void servesOpenApiDocument() {
        String document = client.get().uri("/api-doc").retrieve().body(String.class);

        assertThat(document).contains("/claims").contains("openapi");
    }

    private <T> ResponseEntity<T> post(String body, String correlationId, Class<T> type) {
        var request = client.post().uri("/claims").contentType(MediaType.APPLICATION_JSON).body(body);
        if (correlationId != null) {
            request = request.header("X-Correlation-Id", correlationId);
        }
        return request.retrieve().toEntity(type);
    }
}
