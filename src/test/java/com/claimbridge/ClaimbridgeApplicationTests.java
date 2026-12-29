package com.claimbridge;

import static org.assertj.core.api.Assertions.assertThat;

import org.apache.camel.CamelContext;
import org.apache.camel.ServiceStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, PolicyCoreMockConfiguration.class, KafkaTestConfiguration.class})
class ClaimbridgeApplicationTests {

    @Autowired
    CamelContext camelContext;

    @Autowired
    JdbcClient jdbc;

    @LocalServerPort
    int port;

    @Test
    void databaseSchemaIsMigrated() {
        Integer tables = jdbc.sql("select count(*) from information_schema.tables where table_name = 'received_claim'")
                .query(Integer.class).single();

        assertThat(tables).isEqualTo(1);
    }

    @Test
    void camelContextIsStarted() {
        assertThat(camelContext.getStatus()).isEqualTo(ServiceStatus.Started);
        assertThat(camelContext.getName()).isEqualTo("claimbridge");
    }

    @Test
    void healthEndpointReportsUpOnceAllConsumersHaveStarted() throws InterruptedException {
        RestClient client = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (request, response) -> { })
                .build();
        String body = "";
        for (int attempt = 0; attempt < 50 && !body.contains("\"status\":\"UP\""); attempt++) {
            Thread.sleep(200);
            body = client.get().uri("/actuator/health").retrieve().body(String.class);
        }

        assertThat(body).contains("\"status\":\"UP\"");
    }

    @Test
    void infoEndpointIsExposed() {
        var response = RestClient.create("http://localhost:" + port)
                .get().uri("/actuator/info")
                .retrieve().toBodilessEntity();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
    }
}
