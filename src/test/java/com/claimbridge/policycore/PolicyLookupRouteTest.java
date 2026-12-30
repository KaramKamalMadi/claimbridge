package com.claimbridge.policycore;

import static org.assertj.core.api.Assertions.assertThat;

import com.claimbridge.KafkaTestConfiguration;
import com.claimbridge.PolicyCoreMockConfiguration;
import com.claimbridge.TestcontainersConfiguration;
import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import com.claimbridge.claim.LossType;
import com.claimbridge.claim.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.apache.camel.CamelContext;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.component.resilience4j.ResilienceProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;

@SpringBootTest(properties = {
        "claimbridge.policycore.timeout=500ms",
        "claimbridge.policycore.retries=2",
        "claimbridge.policycore.retry-delay=50ms"})
@Import({TestcontainersConfiguration.class, PolicyCoreMockConfiguration.class, KafkaTestConfiguration.class})
class PolicyLookupRouteTest {

    @Autowired
    ProducerTemplate template;

    @Autowired
    CamelContext camelContext;

    @Autowired
    GenericContainer<?> policyCoreMock;

    @Test
    void answerAfterOneFailureIsFoundByTheRetry() {
        PolicyLookup lookup = lookUp("POL-00000777");

        assertThat(lookup.status()).isEqualTo(PolicyLookup.Status.FOUND);
        assertThat(lookup.policy().policyNumber()).isEqualTo("POL-00000777");
        assertThat(callsFor("POL-00000777")).isEqualTo(2);
    }

    @Test
    void slowAnswerTimesOutAndIsUnavailableAfterTwoRetries() {
        assertThat(lookUp("POL-00000408").status()).isEqualTo(PolicyLookup.Status.UNAVAILABLE);

        assertThat(callsFor("POL-00000408")).isEqualTo(3);
    }

    @Test
    void unknownPolicyIsAnAnswerAndNotRetried() {
        PolicyLookup lookup = lookUp("POL-00000000");

        assertThat(lookup.status()).isEqualTo(PolicyLookup.Status.NOT_FOUND);
        assertThat(callsFor("POL-00000000")).isEqualTo(1);
    }

    @Test
    void unexpectedPolicyDataIsUnavailableWithoutRetry() {
        assertThat(lookUp("POL-00000422").status()).isEqualTo(PolicyLookup.Status.UNAVAILABLE);

        assertThat(callsFor("POL-00000422")).isEqualTo(1);
    }

    @Test
    void breakerStaysOpenForTheConfiguredDuration() {
        ResilienceProcessor breaker = camelContext.getProcessor("policycore-breaker", ResilienceProcessor.class);

        assertThat(breaker.getCircuitBreakerWaitDurationInOpenState()).isEqualTo(30_000);
    }

    private PolicyLookup lookUp(String policyNumber) {
        Claim claim = new Claim(UUID.randomUUID(), ClaimSource.PARTNER_API, "REF-1", policyNumber,
                LocalDate.now().minusDays(1), Instant.now(), LossType.WATER,
                new Money(new BigDecimal("100.00"), "EUR"), null, null, null);
        return template.requestBody("direct:policy-lookup", claim, PolicyLookup.class);
    }

    private int callsFor(String policyNumber) {
        Map<?, ?> answer = RestClient.builder()
                .baseUrl("http://" + policyCoreMock.getHost() + ":" + policyCoreMock.getMappedPort(8080))
                .requestFactory(new SimpleClientHttpRequestFactory())
                .build()
                .post().uri("/__admin/requests/count")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("method", "POST", "url", "/policycore",
                        "bodyPatterns", new Object[] {Map.of("contains", policyNumber)}))
                .retrieve().body(Map.class);
        return ((Number) answer.get("count")).intValue();
    }
}
