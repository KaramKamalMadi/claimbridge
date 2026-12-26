package com.claimbridge;

import static org.assertj.core.api.Assertions.assertThat;

import org.apache.camel.CamelContext;
import org.apache.camel.ServiceStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClaimbridgeApplicationTests {

    @Autowired
    CamelContext camelContext;

    @LocalServerPort
    int port;

    @Test
    void camelContextIsStarted() {
        assertThat(camelContext.getStatus()).isEqualTo(ServiceStatus.Started);
        assertThat(camelContext.getName()).isEqualTo("claimbridge");
    }

    @Test
    void healthEndpointReportsUp() {
        String body = RestClient.create("http://localhost:" + port)
                .get().uri("/actuator/health")
                .retrieve().body(String.class);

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
