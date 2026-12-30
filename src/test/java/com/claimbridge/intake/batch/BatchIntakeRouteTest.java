package com.claimbridge.intake.batch;

import static org.assertj.core.api.Assertions.assertThat;

import com.claimbridge.AuditTrail;
import com.claimbridge.KafkaTestConfiguration;
import com.claimbridge.PolicyCoreMockConfiguration;
import com.claimbridge.TestcontainersConfiguration;
import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import com.claimbridge.claim.Decision;
import com.claimbridge.claim.Outcome;
import com.claimbridge.claim.Reason;
import com.claimbridge.intake.rest.PartnerClaimRequest;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.camel.CamelContext;
import org.apache.camel.EndpointInject;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.builder.AdviceWith;
import org.apache.camel.component.mock.MockEndpoint;
import org.apache.camel.test.spring.junit6.CamelSpringBootTest;
import org.apache.camel.test.spring.junit6.UseAdviceWith;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@CamelSpringBootTest
@UseAdviceWith
@DirtiesContext
@SpringBootTest(properties = {"claimbridge.duplicate-check.lease=1s", "claimbridge.duplicate-check.retry-delay=300ms"})
@Import({TestcontainersConfiguration.class, PolicyCoreMockConfiguration.class, KafkaTestConfiguration.class})
class BatchIntakeRouteTest {

    private static final String HEADER = "broker_ref;policy_no;loss_date;loss_type;amount_eur;description";
    private static final String RECENT = LocalDate.now(ZoneId.of("Europe/Berlin")).minusDays(3)
            .format(DateTimeFormatter.ofPattern("dd.MM.uuuu"));
    private static final Path INBOX = createInbox();

    private static boolean advised;

    @DynamicPropertySource
    static void inbox(DynamicPropertyRegistry registry) {
        registry.add("claimbridge.intake.inbox", INBOX::toString);
    }

    @Autowired
    CamelContext camelContext;

    @EndpointInject("mock:published")
    MockEndpoint published;

    @Autowired
    ProducerTemplate producer;

    @Autowired
    JdbcClient jdbc;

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
        published.setResultWaitTime(15_000);
    }

    @Test
    void processesEveryRowAndMovesFileToDone() throws Exception {
        published.expectedMessageCount(2);

        drop("good.csv", HEADER,
                "B-1;POL-12345678;" + RECENT + ";Leitungswasser;1.250,50;Rohrbruch",
                "B-2;POL-87654321;" + RECENT + ";Sturm;3.900,00;Dach abgedeckt");

        published.assertIsSatisfied();
        Map<String, Claim> claims = publishedByReference();
        assertThat(claims.get("B-1").outcome()).isEqualTo(Outcome.accepted());
        assertThat(claims.get("B-2").outcome()).isEqualTo(Outcome.review(List.of(Reason.AMOUNT_ABOVE_LIMIT)));
        assertThat(claims.values()).allSatisfy(claim -> assertThat(claim.source()).isEqualTo(ClaimSource.BROKER_FILE));
        assertThat(claims.get("B-2").policy().policyNumber()).isEqualTo("POL-87654321");
        awaitFile(INBOX.resolve(".done/good.csv"));
        assertThat(summaryOf("good.csv")).containsEntry("status", "DONE").containsEntry("rows_read", 2)
                .containsEntry("accepted", 1).containsEntry("review", 1).containsEntry("rejected", 0)
                .containsEntry("duplicate", 0).containsEntry("dead_lettered", 0);
    }

    @Test
    void badRowIsRejectedAndTheOthersContinue() throws Exception {
        published.expectedMessageCount(3);

        drop("bad-row.csv", HEADER,
                "B-3;POL-12345678;" + RECENT + ";Feuer;800,00;Küchenbrand",
                "B-4;POL-12345678;" + RECENT + ";Feuer;;Betrag fehlt",
                "B-5;POL-12345678;" + RECENT + ";Glas;120,00;Fenster");

        published.assertIsSatisfied();
        Map<String, Claim> claims = publishedByReference();
        assertThat(claims.get("B-4").outcome()).isEqualTo(Outcome.rejected(List.of(Reason.MISSING_AMOUNT)));
        assertThat(claims.get("B-3").outcome().decision()).isEqualTo(Decision.ACCEPTED);
        assertThat(claims.get("B-5").outcome().decision()).isEqualTo(Decision.ACCEPTED);
        awaitFile(INBOX.resolve(".done/bad-row.csv"));
        assertThat(summaryOf("bad-row.csv")).containsEntry("rows_read", 3).containsEntry("accepted", 2)
                .containsEntry("rejected", 1);
        assertThat(AuditTrail.awaitEntries(jdbc, "external_reference", "B-4")).singleElement()
                .satisfies(entry -> assertThat(entry).containsEntry("decision", "REJECTED")
                        .containsEntry("reasons", "MISSING_AMOUNT").containsEntry("source", "BROKER_FILE"));
    }

    @Test
    void fileWithWrongHeaderMovesToErrorAndPublishesNothing() throws Exception {
        published.expectedMessageCount(0);

        drop("wrong-header.csv", "ref;policy;date;type;amount;text",
                "B-6;POL-12345678;" + RECENT + ";Feuer;800,00;Küchenbrand");

        awaitFile(INBOX.resolve(".error/wrong-header.csv"));
        published.assertIsSatisfied();
        Map<String, Object> summary = summaryOf("wrong-header.csv");
        assertThat(summary).containsEntry("status", "FAILED").containsEntry("rows_read", 0);
        assertThat(summary.get("error").toString()).contains("expected columns");
    }

    @Test
    void fileWithBrokenCsvSyntaxGetsAFailedSummary() throws Exception {
        drop("broken-quote.csv", HEADER, "B-30;POL-12345678;" + RECENT + ";Glas;99,00;\"Fenster");

        awaitFile(INBOX.resolve(".error/broken-quote.csv"));
        Map<String, Object> summary = summaryOf("broken-quote.csv");
        assertThat(summary).containsEntry("status", "FAILED").containsEntry("rows_read", 0);
        assertThat(summary.get("error").toString()).isNotBlank();
    }

    @Test
    void rowThatFailsTechnicallyMovesTheFileToErrorWithOneFailedSummary() throws Exception {
        published.expectedMessageCount(1);
        jdbc.sql("insert into received_claim (delivery_key, claim_id, received_at, confirmed)"
                        + " values ('BROKER_FILE:B-40', :claimId, now() + interval '1 hour', false)")
                .param("claimId", UUID.randomUUID()).update();

        drop("row-fails.csv", HEADER,
                "B-40;POL-12345678;" + RECENT + ";Glas;99,00;Fenster",
                "B-41;POL-12345678;" + RECENT + ";Glas;99,00;Fenster");

        awaitFile(INBOX.resolve(".error/row-fails.csv"));
        published.assertIsSatisfied();
        assertThat(publishedByReference()).containsOnlyKeys("B-41");
        assertThat(summaryOf("row-fails.csv")).containsEntry("status", "FAILED");
    }

    @Test
    void readsFileWithByteOrderMark() throws Exception {
        published.expectedMessageCount(1);

        drop("excel-export.csv", "\uFEFF" + HEADER, "B-7;POL-12345678;" + RECENT + ";Glas;99,00;Fenster");

        published.assertIsSatisfied();
        assertThat(publishedByReference().get("B-7").outcome()).isEqualTo(Outcome.accepted());
        awaitFile(INBOX.resolve(".done/excel-export.csv"));
    }

    @Test
    void readsUpperCaseFileExtension() throws Exception {
        published.expectedMessageCount(1);

        drop("UPPER.CSV", HEADER, "B-8;POL-12345678;" + RECENT + ";Glas;99,00;Fenster");

        published.assertIsSatisfied();
        awaitFile(INBOX.resolve(".done/UPPER.CSV"));
    }

    @Test
    void resentFilePublishesNothingAgain() throws Exception {
        published.expectedMessageCount(2);
        String[] rows = {HEADER,
                "B-10;POL-12345678;" + RECENT + ";Glas;99,00;Fenster",
                "B-11;POL-12345678;" + RECENT + ";Feuer;300,00;Herd"};

        drop("first-delivery.csv", rows);
        awaitFile(INBOX.resolve(".done/first-delivery.csv"));
        drop("second-delivery.csv", rows);
        awaitFile(INBOX.resolve(".done/second-delivery.csv"));

        published.assertIsSatisfied();
        assertThat(summaryOf("second-delivery.csv")).containsEntry("rows_read", 2).containsEntry("duplicate", 2)
                .containsEntry("accepted", 0);
    }

    @Test
    void sameReferenceFromAnotherChannelIsNoDuplicate() throws Exception {
        published.expectedMessageCount(2);

        producer.requestBody("direct:partner-intake", new PartnerClaimRequest("B-12", "POL-12345678",
                LocalDate.now(ZoneId.of("Europe/Berlin")).minusDays(3), "glass",
                new PartnerClaimRequest.Amount(new BigDecimal("99.00"), "EUR"), "Fenster"));
        drop("same-reference.csv", HEADER, "B-12;POL-12345678;" + RECENT + ";Glas;99,00;Fenster");

        published.assertIsSatisfied();
    }

    @Test
    void rowStillInProgressIsRetriedUntilTheLeaseHasExpired() throws Exception {
        published.expectedMessageCount(1);
        UUID original = UUID.randomUUID();
        jdbc.sql("insert into received_claim (delivery_key, claim_id, received_at, confirmed) values ('BROKER_FILE:B-13', :claimId, now(), false)")
                .param("claimId", original).update();

        drop("in-progress.csv", HEADER, "B-13;POL-12345678;" + RECENT + ";Glas;99,00;Fenster");

        published.assertIsSatisfied();
        assertThat(publishedByReference().get("B-13").claimId()).isEqualTo(original);
        awaitFile(INBOX.resolve(".done/in-progress.csv"));
        assertThat(summaryOf("in-progress.csv")).containsEntry("rows_read", 1).containsEntry("accepted", 1);
    }

    @Test
    void rowWithUnknownPolicyIsRejectedAndCanBeResentCorrected() throws Exception {
        published.expectedMessageCount(2);

        drop("unknown-policy.csv", HEADER, "B-14;POL-00000000;" + RECENT + ";Glas;99,00;Fenster");
        awaitFile(INBOX.resolve(".done/unknown-policy.csv"));
        drop("corrected.csv", HEADER, "B-14;POL-12345678;" + RECENT + ";Glas;99,00;Fenster");

        published.assertIsSatisfied();
        assertThat(published.getReceivedExchanges()).extracting(e -> e.getMessage().getBody(Claim.class).outcome())
                .containsExactly(Outcome.rejected(List.of(Reason.UNKNOWN_POLICY)), Outcome.accepted());
    }

    @Test
    void rowDuringAPolicyCoreOutageGoesToReviewAndTheFileToDone() throws Exception {
        published.expectedMessageCount(2);

        drop("outage.csv", HEADER, "B-15;POL-00000503;" + RECENT + ";Glas;99,00;Fenster",
                "B-16;POL-12345678;" + RECENT + ";Glas;99,00;Fenster");

        awaitFile(INBOX.resolve(".done/outage.csv"));
        published.assertIsSatisfied();
        assertThat(published.getReceivedExchanges()).extracting(e -> e.getMessage().getBody(Claim.class).outcome())
                .containsExactly(Outcome.review(List.of(Reason.POLICY_CHECK_PENDING)), Outcome.accepted());
    }

    @Test
    void headerOnlyFileMovesToDone() throws Exception {
        published.expectedMessageCount(0);

        drop("empty.csv", HEADER);

        awaitFile(INBOX.resolve(".done/empty.csv"));
        published.assertIsSatisfied();
        assertThat(summaryOf("empty.csv")).containsEntry("status", "DONE").containsEntry("rows_read", 0);
    }

    private Map<String, Claim> publishedByReference() {
        return published.getReceivedExchanges().stream()
                .map(exchange -> exchange.getMessage().getBody(Claim.class))
                .collect(Collectors.toMap(Claim::externalReference, Function.identity()));
    }

    private Map<String, Object> summaryOf(String fileName) {
        return jdbc.sql("select status, rows_read, accepted, review, rejected, duplicate, dead_lettered, error"
                        + " from batch_summary where file_name = ?")
                .param(fileName).query().singleRow();
    }

    private static void drop(String name, String... lines) throws IOException {
        Path temp = Files.writeString(INBOX.resolve(name + ".part"), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        Files.move(temp, INBOX.resolve(name), StandardCopyOption.ATOMIC_MOVE);
    }

    private static void awaitFile(Path file) throws InterruptedException {
        for (int i = 0; i < 150 && !Files.exists(file); i++) {
            Thread.sleep(100);
        }
        assertThat(file).exists();
    }

    private static Path createInbox() {
        try {
            return Files.createTempDirectory("claimbridge-inbox");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
