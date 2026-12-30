package com.claimbridge;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "camel.component.kafka.brokers=localhost:1",
        "camel.component.kafka.max-block-ms=500"})
@Import({TestcontainersConfiguration.class, PolicyCoreMockConfiguration.class})
class KafkaOutageTest {

    private static final String RECENT = LocalDate.now(ZoneId.of("Europe/Berlin")).minusDays(3)
            .format(DateTimeFormatter.ofPattern("dd.MM.uuuu"));
    private static final Path INBOX = createInbox();

    @DynamicPropertySource
    static void inbox(DynamicPropertyRegistry registry) {
        registry.add("claimbridge.intake.inbox", INBOX::toString);
    }

    @Autowired
    JdbcClient jdbc;

    @LocalServerPort
    int port;

    @Test
    void batchRowsThatCannotBePublishedGoToTheDeadLetterTableAndTheFileToDone() throws Exception {
        drop("kafka-down.csv",
                "broker_ref;policy_no;loss_date;loss_type;amount_eur;description",
                "K-1;POL-12345678;" + RECENT + ";Glas;99,00;Fenster",
                "K-2;POL-00000000;" + RECENT + ";Glas;99,00;Fenster");

        awaitFile(INBOX.resolve(".done/kafka-down.csv"));
        List<Map<String, Object>> deadLetters = jdbc.sql(
                        "select external_reference, topic, payload::text as payload, error from dead_letter"
                                + " where external_reference in ('K-1', 'K-2') order by external_reference")
                .query().listOfRows();
        assertThat(deadLetters).extracting(row -> row.get("topic")).containsExactly("claims.accepted", "claims.rejected");
        assertThat(deadLetters.getFirst().get("payload").toString()).contains("\"externalReference\": \"K-1\"");
        assertThat(deadLetters.getFirst().get("error").toString()).isNotBlank();
        assertThat(receivedKeys("BROKER_FILE:K-1")).isZero();
        assertThat(jdbc.sql("select rows_read, dead_lettered from batch_summary where file_name = 'kafka-down.csv'")
                .query().singleRow()).containsEntry("rows_read", 2).containsEntry("dead_lettered", 2);
    }

    @Test
    void restCallerGets503AndCanResendLater() {
        RestClient client = RestClient.builder().baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (request, response) -> { }).build();

        ResponseEntity<String> response = client.post().uri("/claims").contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"claimNumber":"R-503","policyNo":"POL-12345678","dateOfLoss":"%s",
                         "category":"water","amount":{"value":100.00,"currency":"EUR"}}
                        """.formatted(LocalDate.now().minusDays(2)))
                .retrieve().toEntity(String.class);

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getHeaders().getFirst("Retry-After")).isNotNull();
        assertThat(receivedKeys("PARTNER_API:R-503")).isZero();
        assertThat(jdbc.sql("select count(*) from dead_letter where external_reference = 'R-503'")
                .query(Integer.class).single()).isZero();
    }

    private int receivedKeys(String key) {
        return jdbc.sql("select count(*) from received_claim where delivery_key = ?").param(key).query(Integer.class).single();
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
