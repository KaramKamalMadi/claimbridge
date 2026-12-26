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
import org.junit.jupiter.api.AfterAll;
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

    @AfterAll
    static void forgetAdvice() {
        advised = false;
    }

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

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getHeaders().getFirst("X-Correlation-Id")).isEqualTo("abc-123");
        assertThat(response.getBody().correlationId()).isEqualTo("abc-123");
    }

    @Test
    void generatesCorrelationIdFromClaimId() {
        ResponseEntity<ClaimReceipt> response = post(VALID_CLAIM, null, ClaimReceipt.class);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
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
    void blankCorrelationIdFallsBackToClaimId() {
        ResponseEntity<ClaimReceipt> response = post(VALID_CLAIM, " ", ClaimReceipt.class);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody().correlationId()).isEqualTo(response.getBody().claimId().toString());
    }

    @Test
    void rejectsEmptyBodyWith400() throws Exception {
        next.expectedMessageCount(0);

        assertThat(post("", null, String.class).getStatusCode().value()).isEqualTo(400);
        assertThat(post("null", null, String.class).getStatusCode().value()).isEqualTo(400);
        next.assertIsSatisfied();
    }

    @Test
    void ignoresUnknownFields() {
        String withExtraField = VALID_CLAIM.replace("{\"claimNumber\"", "{\"channel\":\"web\",\"claimNumber\"");

        assertThat(post(withExtraField, null, String.class).getStatusCode().value()).isEqualTo(202);
    }

    @Test
    void rejectsNonIsoDateWith400() {
        String germanDate = VALID_CLAIM.replace("2026-12-01", "01.12.2026");

        assertThat(post(germanDate, null, String.class).getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void doesNotPassOtherRequestHeadersOn() throws Exception {
        next.expectedMessageCount(1);

        ResponseEntity<String> response = client.post().uri("/claims").contentType(MediaType.APPLICATION_JSON)
                .header("X-Secret-Token", "s3cr3t").body(VALID_CLAIM).retrieve().toEntity(String.class);

        next.assertIsSatisfied();
        assertThat(response.getHeaders().containsHeader("X-Secret-Token")).isFalse();
        assertThat(next.getReceivedExchanges().getFirst().getMessage().getHeaders()).doesNotContainKey("X-Secret-Token");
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
