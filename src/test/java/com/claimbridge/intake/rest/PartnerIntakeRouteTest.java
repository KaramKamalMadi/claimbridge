package com.claimbridge.intake.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.claimbridge.AuditTrail;
import com.claimbridge.ClaimEvents;
import com.claimbridge.KafkaTestConfiguration;
import com.claimbridge.PolicyCoreMockConfiguration;
import com.claimbridge.TestcontainersConfiguration;
import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import com.claimbridge.claim.Outcome;
import com.claimbridge.claim.Reason;
import com.claimbridge.duplicate.ReceivedClaimRepository;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.camel.CamelContext;
import org.apache.camel.EndpointInject;
import org.apache.camel.builder.AdviceWith;
import org.apache.camel.component.mock.MockEndpoint;
import org.apache.camel.test.spring.junit6.CamelSpringBootTest;
import org.apache.camel.test.spring.junit6.UseAdviceWith;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;
import org.testcontainers.kafka.KafkaContainer;

@CamelSpringBootTest
@UseAdviceWith
@DirtiesContext
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, PolicyCoreMockConfiguration.class, KafkaTestConfiguration.class})
class PartnerIntakeRouteTest {

    private static final String CLAIM_TEMPLATE = """
            {"claimNumber":"%s","policyNo":"POL-12345678","dateOfLoss":"%s",
             "category":"water","amount":{"value":1250.00,"currency":"EUR"},
             "description":"Burst pipe in the kitchen"}
            """;

    @Autowired
    CamelContext camelContext;

    @EndpointInject("mock:published")
    MockEndpoint published;

    @Autowired
    ReceivedClaimRepository receivedClaims;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    KafkaContainer kafka;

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
            AdviceWith.adviceWith(camelContext, "claim-publisher", route -> route.weaveAddLast().to("mock:published"));
            advised = true;
        }
        camelContext.start();
        published.reset();
        client = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (request, response) -> { })
                .build();
    }

    @Test
    void acceptsClaimWith202AndReceipt() throws Exception {
        published.expectedMessageCount(1);

        String reference = newReference();

        ResponseEntity<ClaimReceipt> response = post(validClaim(reference), null, ClaimReceipt.class);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        UUID claimId = response.getBody().claimId();
        published.assertIsSatisfied();
        Claim claim = published.getReceivedExchanges().getFirst().getMessage().getBody(Claim.class);
        assertThat(claim.claimId()).isEqualTo(claimId);
        assertThat(claim.source()).isEqualTo(ClaimSource.PARTNER_API);
        assertThat(claim.externalReference()).isEqualTo(reference);
        assertThat(claim.outcome()).isEqualTo(Outcome.accepted());
        assertThat(claim.policy().holderName()).isEqualTo("Erika Mustermann");
        assertThat(claim.policy().policyNumber()).isEqualTo("POL-12345678");
    }

    @Test
    void unknownPolicyIsRejectedWith400() throws Exception {
        published.expectedMessageCount(1);

        ResponseEntity<String> response = post(validClaim().replace("POL-12345678", "POL-00000000"), null, String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).contains("UNKNOWN_POLICY");
        published.assertIsSatisfied();
        assertThat(published.getReceivedExchanges().getFirst().getMessage().getBody(Claim.class).outcome())
                .isEqualTo(Outcome.rejected(List.of(Reason.UNKNOWN_POLICY)));
    }

    @Test
    void lossAfterTheCoverageEndedIsRejectedWith400() throws Exception {
        published.expectedMessageCount(1);

        ResponseEntity<String> response = post(validClaim().replace("POL-12345678", "POL-99999999"), null, String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).contains("POLICY_NOT_ACTIVE");
        published.assertIsSatisfied();
        assertThat(published.getReceivedExchanges().getFirst().getMessage().getBody(Claim.class).outcome())
                .isEqualTo(Outcome.rejected(List.of(Reason.POLICY_NOT_ACTIVE)));
    }

    @Test
    void policyCoreOutageSendsTheClaimToReview() throws Exception {
        published.expectedMessageCount(2);

        ResponseEntity<ClaimReceipt> unavailable = post(validClaim().replace("POL-12345678", "POL-00000503"), null, ClaimReceipt.class);
        ResponseEntity<ClaimReceipt> internalFault = post(validClaim().replace("POL-12345678", "POL-00000500"), null, ClaimReceipt.class);

        assertThat(unavailable.getStatusCode().value()).isEqualTo(202);
        assertThat(internalFault.getStatusCode().value()).isEqualTo(202);
        published.assertIsSatisfied();
        assertThat(published.getReceivedExchanges()).extracting(e -> e.getMessage().getBody(Claim.class).outcome())
                .containsOnly(Outcome.review(List.of(Reason.POLICY_CHECK_PENDING)));
    }

    @Test
    void claimRejectedForItsPolicyCanBeResentCorrected() {
        String reference = newReference();

        ResponseEntity<String> rejected = post(validClaim(reference).replace("POL-12345678", "POL-00000000"), null, String.class);
        ResponseEntity<String> corrected = post(validClaim(reference), null, String.class);

        assertThat(rejected.getStatusCode().value()).isEqualTo(400);
        assertThat(corrected.getStatusCode().value()).isEqualTo(202);
    }

    @Test
    void rejectsInvalidClaimWith400AndReasons() throws Exception {
        published.expectedMessageCount(1);
        String invalid = validClaim().replace("POL-12345678", "123").replace("\"water\"", "\"flood\"");

        ResponseEntity<String> response = post(invalid, null, String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).contains("INVALID_POLICY_NUMBER", "MISSING_LOSS_TYPE", "claimId");
        published.assertIsSatisfied();
        Claim claim = published.getReceivedExchanges().getFirst().getMessage().getBody(Claim.class);
        assertThat(claim.outcome()).isEqualTo(Outcome.rejected(List.of(Reason.INVALID_POLICY_NUMBER, Reason.MISSING_LOSS_TYPE)));
    }

    @Test
    void claimForReviewStillGets202() throws Exception {
        published.expectedMessageCount(1);

        ResponseEntity<String> response = post(validClaim().replace("1250.00", "5000.00"), null, String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        published.assertIsSatisfied();
        assertThat(published.getReceivedExchanges().getFirst().getMessage().getBody(Claim.class).outcome())
                .isEqualTo(Outcome.review(List.of(Reason.AMOUNT_ABOVE_LIMIT)));
    }

    @Test
    void sameClaimTwiceGets200WithTheFirstClaimIdAndIsPublishedOnce() throws Exception {
        published.expectedMessageCount(1);
        String claim = validClaim();

        ResponseEntity<ClaimReceipt> first = post(claim, null, ClaimReceipt.class);
        ResponseEntity<ClaimReceipt> second = post(claim, null, ClaimReceipt.class);

        assertThat(first.getStatusCode().value()).isEqualTo(202);
        assertThat(second.getStatusCode().value()).isEqualTo(200);
        assertThat(second.getBody().claimId()).isEqualTo(first.getBody().claimId());
        published.assertIsSatisfied();
    }

    @Test
    void rejectedClaimCanBeSentAgainOnceFixed() throws Exception {
        published.expectedMessageCount(2);
        String reference = newReference();

        ResponseEntity<String> rejected = post(validClaim(reference).replace("POL-12345678", "123"), null, String.class);
        ResponseEntity<String> fixed = post(validClaim(reference), null, String.class);

        assertThat(rejected.getStatusCode().value()).isEqualTo(400);
        assertThat(fixed.getStatusCode().value()).isEqualTo(202);
        published.assertIsSatisfied();
    }

    @Test
    void failedProcessingDoesNotBlockARetry() throws Exception {
        published.expectedMessageCount(2);
        published.whenExchangeReceived(1, exchange -> {
            throw new IllegalStateException("event backbone down");
        });
        String claim = validClaim();

        ResponseEntity<String> failed = post(claim, null, String.class);
        ResponseEntity<String> retried = post(claim, null, String.class);

        assertThat(failed.getStatusCode().value()).isEqualTo(500);
        assertThat(retried.getStatusCode().value()).isEqualTo(202);
        published.assertIsSatisfied();
    }

    @Test
    void keyIsConfirmedOnceTheClaimIsPublished() {
        String reference = newReference();

        post(validClaim(reference), null, String.class);

        assertThat(receivedClaims.find("PARTNER_API:" + reference)).hasValueSatisfying(received -> assertThat(received.confirmed()).isTrue());
    }

    @Test
    void duplicateOfAClaimStillInProgressGets409() throws Exception {
        published.expectedMessageCount(0);
        String reference = newReference();
        insertKey("PARTNER_API:" + reference, UUID.randomUUID(), Instant.now());

        ResponseEntity<String> response = post(validClaim(reference), null, String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getHeaders().getFirst("Retry-After")).isNotBlank();
        published.assertIsSatisfied();
    }

    @Test
    void claimLeftUnfinishedByACrashIsProcessedWithItsOriginalClaimId() throws Exception {
        published.expectedMessageCount(1);
        String reference = newReference();
        UUID original = UUID.randomUUID();
        insertKey("PARTNER_API:" + reference, original, Instant.now().minus(Duration.ofMinutes(10)));

        ResponseEntity<ClaimReceipt> response = post(validClaim(reference), null, ClaimReceipt.class);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody().claimId()).isEqualTo(original);
        assertThat(response.getBody().correlationId()).isEqualTo(original.toString());
        published.assertIsSatisfied();
        assertThat(published.getReceivedExchanges().getFirst().getMessage().getBody(Claim.class).claimId()).isEqualTo(original);
    }

    @Test
    void usesCallerCorrelationId() {
        ResponseEntity<ClaimReceipt> response = post(validClaim(), "abc-123", ClaimReceipt.class);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getHeaders().getFirst("X-Correlation-Id")).isEqualTo("abc-123");
        assertThat(response.getBody().correlationId()).isEqualTo("abc-123");
    }

    @Test
    void generatesCorrelationIdFromClaimId() {
        ResponseEntity<ClaimReceipt> response = post(validClaim(), null, ClaimReceipt.class);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        String claimId = response.getBody().claimId().toString();
        assertThat(response.getBody().correlationId()).isEqualTo(claimId);
        assertThat(response.getHeaders().getFirst("X-Correlation-Id")).isEqualTo(claimId);
    }

    @Test
    void rejectsMalformedJsonWith400() throws Exception {
        published.expectedMessageCount(0);

        ResponseEntity<String> response = post("{\"claimNumber\": ", null, String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        published.assertIsSatisfied();
    }

    @Test
    void blankCorrelationIdFallsBackToClaimId() {
        ResponseEntity<ClaimReceipt> response = post(validClaim(), " ", ClaimReceipt.class);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody().correlationId()).isEqualTo(response.getBody().claimId().toString());
    }

    @Test
    void rejectsEmptyBodyWith400() throws Exception {
        published.expectedMessageCount(0);

        assertThat(post("", null, String.class).getStatusCode().value()).isEqualTo(400);
        assertThat(post("null", null, String.class).getStatusCode().value()).isEqualTo(400);
        published.assertIsSatisfied();
    }

    @Test
    void ignoresUnknownFields() {
        String withExtraField = validClaim().replace("{\"claimNumber\"", "{\"channel\":\"web\",\"claimNumber\"");

        assertThat(post(withExtraField, null, String.class).getStatusCode().value()).isEqualTo(202);
    }

    @Test
    void rejectsNonIsoDateWith400() {
        String germanDate = validClaim().replaceAll("\\d{4}-\\d{2}-\\d{2}", "01.12.2026");

        assertThat(post(germanDate, null, String.class).getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void acceptedClaimIsPublishedToKafkaAndTheResponseCarriesNoKafkaHeaders() {
        ResponseEntity<ClaimReceipt> response = post(validClaim(), "corr-kafka", ClaimReceipt.class);

        ConsumerRecord<String, String> event = ClaimEvents.await(kafka, "claims.accepted", response.getBody().claimId());
        assertThat(ClaimEvents.header(event, "X-Correlation-Id")).isEqualTo("corr-kafka");
        assertThat(response.getHeaders().headerNames()).noneMatch(name -> name.toLowerCase().startsWith("kafka"));
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
    }

    @Test
    void publishedClaimIsInTheAuditTrailUnderItsCorrelationId() throws Exception {
        ResponseEntity<ClaimReceipt> response = post(validClaim(), "corr-audit-1", ClaimReceipt.class);

        List<Map<String, Object>> entries = AuditTrail.awaitEntries(jdbc, "correlation_id", "corr-audit-1");
        assertThat(entries).singleElement().satisfies(entry -> {
            assertThat(entry).containsEntry("claim_id", response.getBody().claimId()).containsEntry("decision", "ACCEPTED")
                    .containsEntry("source", "PARTNER_API").containsEntry("reasons", "");
            assertThat(entry.get("claim").toString()).contains("Erika Mustermann").contains("reportedAt");
        });
    }

    @Test
    void duplicateIsNotAuditedAgain() throws Exception {
        String reference = newReference();
        String claim = validClaim(reference);

        post(claim, null, ClaimReceipt.class);
        assertThat(post(claim, null, ClaimReceipt.class).getStatusCode().value()).isEqualTo(200);

        assertThat(AuditTrail.awaitEntries(jdbc, "external_reference", reference)).hasSize(1);
    }

    @Test
    void doesNotPassOtherRequestHeadersOn() throws Exception {
        published.expectedMessageCount(1);

        ResponseEntity<String> response = client.post().uri("/claims").contentType(MediaType.APPLICATION_JSON)
                .header("X-Secret-Token", "s3cr3t").body(validClaim()).retrieve().toEntity(String.class);

        published.assertIsSatisfied();
        assertThat(response.getHeaders().containsHeader("X-Secret-Token")).isFalse();
        assertThat(published.getReceivedExchanges().getFirst().getMessage().getHeaders()).doesNotContainKey("X-Secret-Token");
    }

    @Test
    void servesOpenApiDocument() {
        String document = client.get().uri("/api-doc").retrieve().body(String.class);

        assertThat(document).contains("/claims").contains("openapi");
    }

    private void insertKey(String key, UUID claimId, Instant receivedAt) {
        jdbc.sql("insert into received_claim (delivery_key, claim_id, received_at, confirmed) values (:key, :claimId, :receivedAt, false)")
                .param("key", key).param("claimId", claimId).param("receivedAt", Timestamp.from(receivedAt))
                .update();
    }

    private static String newReference() {
        return "P-" + UUID.randomUUID();
    }

    private static String validClaim() {
        return validClaim(newReference());
    }

    private static String validClaim(String reference) {
        return CLAIM_TEMPLATE.formatted(reference, LocalDate.now(ZoneId.of("Europe/Berlin")).minusDays(5));
    }

    private <T> ResponseEntity<T> post(String body, String correlationId, Class<T> type) {
        var request = client.post().uri("/claims").contentType(MediaType.APPLICATION_JSON).body(body);
        if (correlationId != null) {
            request = request.header("X-Correlation-Id", correlationId);
        }
        return request.retrieve().toEntity(type);
    }
}
