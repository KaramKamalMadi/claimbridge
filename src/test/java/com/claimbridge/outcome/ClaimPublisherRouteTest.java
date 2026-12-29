package com.claimbridge.outcome;

import static org.assertj.core.api.Assertions.assertThat;

import com.claimbridge.ClaimEvents;
import com.claimbridge.KafkaTestConfiguration;
import com.claimbridge.PolicyCoreMockConfiguration;
import com.claimbridge.TestcontainersConfiguration;
import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import com.claimbridge.claim.LossType;
import com.claimbridge.claim.Money;
import com.claimbridge.claim.Outcome;
import com.claimbridge.claim.Reason;
import com.claimbridge.support.CorrelationId;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.apache.camel.Exchange;
import org.apache.camel.ProducerTemplate;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest
@Import({TestcontainersConfiguration.class, PolicyCoreMockConfiguration.class, KafkaTestConfiguration.class})
class ClaimPublisherRouteTest {

    @Autowired
    ProducerTemplate template;

    @Autowired
    KafkaContainer kafka;

    @Test
    void acceptedClaimIsPublishedAsJsonWithItsClaimIdAsKeyAndTheCorrelationId() {
        Claim claim = claim(Outcome.accepted());

        publish(claim, "corr-42");

        ConsumerRecord<String, String> event = ClaimEvents.await(kafka, "claims.accepted", claim.claimId());
        assertThat(event.value())
                .contains("\"claimId\":\"" + claim.claimId() + "\"")
                .contains("\"lossDate\":\"2026-12-20\"")
                .contains("\"decision\":\"ACCEPTED\"");
        assertThat(ClaimEvents.header(event, CorrelationId.HEADER)).isEqualTo("corr-42");
        assertThat(event.headers()).extracting(header -> header.key()).containsExactly(CorrelationId.HEADER);
    }

    @Test
    void claimForReviewGoesToClaimsReviewWithItsReasons() {
        Claim claim = claim(Outcome.review(List.of(Reason.POLICY_CHECK_PENDING)));

        publish(claim, "corr-43");

        assertThat(ClaimEvents.await(kafka, "claims.review", claim.claimId()).value())
                .contains("\"reasons\":[\"POLICY_CHECK_PENDING\"]");
    }

    @Test
    void rejectedClaimGoesToClaimsRejected() {
        Claim claim = claim(Outcome.rejected(List.of(Reason.UNKNOWN_POLICY)));

        publish(claim, "corr-44");

        assertThat(ClaimEvents.await(kafka, "claims.rejected", claim.claimId()).value())
                .contains("\"decision\":\"REJECTED\"");
    }

    @Test
    void leavesTheClaimAsBodyAndAddsNoHeaders() {
        Claim claim = claim(Outcome.accepted());

        Exchange exchange = publish(claim, "corr-45");

        assertThat(exchange.getException()).isNull();
        assertThat(exchange.getMessage().getBody()).isEqualTo(claim);
        assertThat(exchange.getMessage().getHeaders()).containsOnlyKeys(CorrelationId.HEADER);
    }

    private Exchange publish(Claim claim, String correlationId) {
        return template.request("direct:publish", exchange -> {
            exchange.getMessage().setBody(claim);
            exchange.getMessage().setHeader(CorrelationId.HEADER, correlationId);
        });
    }

    private static Claim claim(Outcome outcome) {
        return new Claim(UUID.randomUUID(), ClaimSource.PARTNER_API, "REF-" + UUID.randomUUID(), "POL-12345678",
                LocalDate.of(2026, 12, 20), Instant.parse("2026-12-21T08:00:00Z"), LossType.WATER,
                new Money(new BigDecimal("1250.00"), "EUR"), "Burst pipe", null, outcome);
    }
}
