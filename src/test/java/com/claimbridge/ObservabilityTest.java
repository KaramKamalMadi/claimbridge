package com.claimbridge;

import static org.assertj.core.api.Assertions.assertThat;

import com.claimbridge.intake.rest.ClaimReceipt;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

@AutoConfigureMetrics
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, PolicyCoreMockConfiguration.class, KafkaTestConfiguration.class})
class ObservabilityTest {

    private static final Path INBOX = createInbox();
    private static final Pattern PUBLISHED_LINE = Pattern.compile("\\[([^\\]]*)] claim-publisher +: Claim (\\S+) [A-Z]+");

    @DynamicPropertySource
    static void inbox(DynamicPropertyRegistry registry) {
        registry.add("claimbridge.intake.inbox", INBOX::toString);
    }

    @LocalServerPort
    int port;

    @Test
    void prometheusEndpointShowsRouteMetricsAndPublishedClaimsByDecision() {
        ClaimReceipt receipt = postClaim("corr-metrics-1");

        String metrics = client().get().uri("/actuator/prometheus").retrieve().body(String.class);

        assertThat(receipt).isNotNull();
        assertThat(metrics).contains("camel_exchanges_total{").contains("camel_exchanges_failed_total{")
                .contains("camel_route_policy_seconds_count{").contains("routeId=\"claim-publisher\"")
                .contains("jvm_memory_used_bytes").contains("hikaricp_connections");
        assertThat(metrics).containsPattern("claimbridge_claims_published_total\\{.*decision=\"ACCEPTED\".*} [1-9]");
    }

    @Test
    void logLinesOfAClaimCarryItsCorrelationId(CapturedOutput output) {
        ClaimReceipt receipt = postClaim("corr-log-1");

        assertThat(output.getOut().lines().filter(line -> line.contains("Claim " + receipt.claimId() + " ACCEPTED")))
                .singleElement().asString().contains("[corr-log-1]");
    }

    @Test
    void logLinesOfBrokerRowsNeverCarryTheCorrelationIdOfAnotherClaim(CapturedOutput output) throws Exception {
        String date = LocalDate.now().minusDays(2).format(DateTimeFormatter.ofPattern("dd.MM.uuuu"));
        for (String file : List.of("obs-1.csv", "obs-2.csv")) {
            Path part = Files.writeString(INBOX.resolve(file + ".part"), String.join("\n",
                    "broker_ref;policy_no;loss_date;loss_type;amount_eur;description",
                    file + "-A;POL-12345678;" + date + ";Glas;99,00;Fenster",
                    file + "-B;POL-00000000;" + date + ";Glas;99,00;Fenster") + "\n");
            Files.move(part, INBOX.resolve(file), StandardCopyOption.ATOMIC_MOVE);
            for (int i = 0; i < 150 && !Files.exists(INBOX.resolve(".done/" + file)); i++) {
                Thread.sleep(100);
            }
        }

        List<Matcher> published = output.getOut().lines().map(PUBLISHED_LINE::matcher).filter(Matcher::find).toList();
        assertThat(published).hasSizeGreaterThanOrEqualTo(4)
                .allSatisfy(line -> assertThat(line.group(1)).isEqualTo(line.group(2)));
        assertThat(output.getOut().lines().filter(line -> line.contains("Reading broker file obs-2.csv")))
                .singleElement().asString().contains("[] ");
    }

    @Test
    void failedAuditWriteIsLoggedWithTheClaimId(CapturedOutput output) throws InterruptedException {
        ClaimReceipt receipt = client().post().uri("/claims").contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"claimNumber":"audit-fails","policyNo":"POL-12345678","dateOfLoss":"%s",
                         "category":"water","amount":{"value":100.00,"currency":"EUR"},"description":"nul \\u0000 byte"}
                        """.formatted(LocalDate.now().minusDays(2)))
                .retrieve().body(ClaimReceipt.class);

        String expected = "Audit entry for claim " + receipt.claimId() + " could not be written";
        for (int i = 0; i < 50 && !output.getOut().contains(expected); i++) {
            Thread.sleep(100);
        }
        assertThat(output.getOut()).contains(expected);
    }

    private static Path createInbox() {
        try {
            return Files.createTempDirectory("claimbridge-inbox");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private ClaimReceipt postClaim(String correlationId) {
        return client().post().uri("/claims").contentType(MediaType.APPLICATION_JSON)
                .header("X-Correlation-Id", correlationId)
                .body("""
                        {"claimNumber":"%s","policyNo":"POL-12345678","dateOfLoss":"%s",
                         "category":"water","amount":{"value":100.00,"currency":"EUR"}}
                        """.formatted(correlationId, LocalDate.now().minusDays(2)))
                .retrieve().body(ClaimReceipt.class);
    }

    private RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }
}
