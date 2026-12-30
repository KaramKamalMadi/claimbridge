package com.claimbridge;

import static org.assertj.core.api.Assertions.assertThat;

import com.claimbridge.intake.rest.ClaimReceipt;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

@AutoConfigureMetrics
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, PolicyCoreMockConfiguration.class, KafkaTestConfiguration.class})
class ObservabilityTest {

    @LocalServerPort
    int port;

    @Test
    void prometheusEndpointShowsRouteMetricsAndPublishedClaimsByDecision() {
        ClaimReceipt receipt = postClaim("corr-metrics-1");

        String metrics = client().get().uri("/actuator/prometheus").retrieve().body(String.class);

        assertThat(receipt).isNotNull();
        assertThat(metrics).contains("camel_exchanges_total{").contains("routeId=\"claim-publisher\"")
                .contains("jvm_memory_used_bytes").contains("hikaricp_connections");
        assertThat(metrics).containsPattern("claimbridge_claims_published_total\\{.*decision=\"ACCEPTED\".*} [1-9]");
    }

    @Test
    void logLinesOfAClaimCarryItsCorrelationId(CapturedOutput output) {
        ClaimReceipt receipt = postClaim("corr-log-1");

        assertThat(output.getOut().lines().filter(line -> line.contains("Claim " + receipt.claimId() + " ACCEPTED")))
                .singleElement().asString().contains("[corr-log-1]");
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
