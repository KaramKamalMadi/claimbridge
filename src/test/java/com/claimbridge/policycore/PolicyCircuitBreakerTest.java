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
import java.util.UUID;
import org.apache.camel.CamelContext;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.component.resilience4j.ResilienceProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = {
        "claimbridge.policycore.retries=0",
        "claimbridge.policycore.circuit-breaker.minimum-calls=2",
        "claimbridge.policycore.circuit-breaker.sliding-window=2",
        "claimbridge.policycore.circuit-breaker.open-duration=1s"})
@Import({TestcontainersConfiguration.class, PolicyCoreMockConfiguration.class, KafkaTestConfiguration.class})
class PolicyCircuitBreakerTest {

    private static final String ACTIVE = "POL-12345678";
    private static final String DOWN = "POL-00000503";
    private static final String UNKNOWN = "POL-00000000";

    @Autowired
    ProducerTemplate template;

    @Autowired
    CamelContext camelContext;

    @BeforeEach
    void closeBreaker() {
        breaker().transitionToCloseState();
    }

    @Test
    void opensAfterRepeatedFailuresAndThenFailsFast() {
        lookUp(DOWN);
        lookUp(DOWN);

        assertThat(breaker().getCircuitBreakerState()).isEqualTo("OPEN");
        assertThat(lookUp(ACTIVE).status()).isEqualTo(PolicyLookup.Status.UNAVAILABLE);
    }

    @Test
    void closesAgainOnceTheOpenDurationHasPassedAndPolicyCoreAnswers() throws InterruptedException {
        lookUp(DOWN);
        lookUp(DOWN);

        Thread.sleep(1_100);

        assertThat(lookUp(ACTIVE).status()).isEqualTo(PolicyLookup.Status.FOUND);
        assertThat(breaker().getCircuitBreakerState()).isEqualTo("CLOSED");
    }

    @Test
    void unknownPoliciesDoNotOpenIt() {
        assertThat(lookUp(UNKNOWN).status()).isEqualTo(PolicyLookup.Status.NOT_FOUND);
        assertThat(lookUp(UNKNOWN).status()).isEqualTo(PolicyLookup.Status.NOT_FOUND);

        assertThat(breaker().getCircuitBreakerState()).isEqualTo("CLOSED");
        assertThat(lookUp(ACTIVE).status()).isEqualTo(PolicyLookup.Status.FOUND);
    }

    private ResilienceProcessor breaker() {
        return camelContext.getProcessor("policycore-breaker", ResilienceProcessor.class);
    }

    private PolicyLookup lookUp(String policyNumber) {
        Claim claim = new Claim(UUID.randomUUID(), ClaimSource.PARTNER_API, "REF-1", policyNumber,
                LocalDate.now().minusDays(1), Instant.now(), LossType.WATER,
                new Money(new BigDecimal("100.00"), "EUR"), null, null, null);
        return template.requestBody("direct:policy-lookup", claim, PolicyLookup.class);
    }
}
