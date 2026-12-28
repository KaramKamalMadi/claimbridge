package com.claimbridge.duplicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.claimbridge.TestcontainersConfiguration;
import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.apache.camel.Exchange;
import org.apache.camel.impl.DefaultCamelContext;
import org.apache.camel.support.DefaultExchange;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfiguration.class, ReceivedClaimRepository.class, ReceivedClaimRepositoryTest.Settings.class})
class ReceivedClaimRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-27T10:00:00Z");
    private static final Duration LEASE = Duration.ofMinutes(2);

    @Autowired
    ReceivedClaimRepository repository;

    @Autowired
    JdbcClient jdbc;

    @Test
    void storesAKeyOnlyOnce() {
        assertThat(repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-1")).isTrue();
        assertThat(repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-1")).isFalse();
    }

    @Test
    void theStoringDeliveryBecomesTheOwner() {
        UUID claimId = UUID.randomUUID();
        Exchange first = exchangeFor(claimId);
        Exchange second = exchangeFor(UUID.randomUUID());

        repository.add(first, "PARTNER_API:P-2");
        repository.add(second, "PARTNER_API:P-2");

        assertThat(first.getProperty(ReceivedClaimRepository.OWNED_CLAIM_ID)).isEqualTo(claimId);
        assertThat(second.getProperty(ReceivedClaimRepository.OWNED_CLAIM_ID)).isNull();
    }

    @Test
    void aNewKeyIsInProgressUntilConfirmed() {
        UUID claimId = UUID.randomUUID();
        Exchange exchange = exchangeFor(claimId);
        repository.add(exchange, "PARTNER_API:P-3");

        assertThat(repository.find("PARTNER_API:P-3")).contains(new ReceivedClaim(claimId, false));
        repository.confirm(exchange, "PARTNER_API:P-3");
        assertThat(repository.find("PARTNER_API:P-3")).contains(new ReceivedClaim(claimId, true));
        assertThat(repository.find("PARTNER_API:unknown")).isEmpty();
    }

    @Test
    void aDuplicateCanNeitherConfirmNorRemoveTheOwnersKey() {
        repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-4");
        Exchange duplicate = exchangeFor(UUID.randomUUID());
        repository.add(duplicate, "PARTNER_API:P-4");

        assertThat(repository.confirm(duplicate, "PARTNER_API:P-4")).isFalse();
        assertThat(repository.remove(duplicate, "PARTNER_API:P-4")).isFalse();
        assertThat(repository.find("PARTNER_API:P-4")).hasValueSatisfying(received -> assertThat(received.confirmed()).isFalse());
    }

    @Test
    void theOwnerRemovesItsKeyAfterAFailure() {
        Exchange owner = exchangeFor(UUID.randomUUID());
        repository.add(owner, "PARTNER_API:P-5");

        assertThat(repository.remove(owner, "PARTNER_API:P-5")).isTrue();
        assertThat(repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-5")).isTrue();
    }

    @Test
    void anUnconfirmedKeyOlderThanTheLeaseIsTakenOverWithItsOriginalClaimId() {
        UUID original = UUID.randomUUID();
        insertKey("PARTNER_API:P-6", original, false, NOW.minus(LEASE).minusSeconds(1));
        Exchange retry = exchangeFor(UUID.randomUUID());

        assertThat(repository.add(retry, "PARTNER_API:P-6")).isTrue();
        assertThat(retry.getProperty(ReceivedClaimRepository.OWNED_CLAIM_ID)).isEqualTo(original);
        assertThat(repository.find("PARTNER_API:P-6")).contains(new ReceivedClaim(original, false));
    }

    @Test
    void anUnconfirmedKeyWithinTheLeaseIsNotTakenOver() {
        insertKey("PARTNER_API:P-7", UUID.randomUUID(), false, NOW.minus(LEASE).plusSeconds(1));

        assertThat(repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-7")).isFalse();
    }

    @Test
    void aConfirmedKeyIsNeverTakenOver() {
        insertKey("PARTNER_API:P-8", UUID.randomUUID(), true, NOW.minus(Duration.ofDays(30)));

        assertThat(repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-8")).isFalse();
    }

    @Test
    void deletesOnlyKeysReceivedBeforeTheGivenTime() {
        repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-9");

        assertThat(repository.deleteReceivedBefore(NOW)).isZero();
        assertThat(repository.deleteReceivedBefore(NOW.plusSeconds(1))).isEqualTo(1);
        assertThat(repository.contains("PARTNER_API:P-9")).isFalse();
    }

    @Test
    void cannotStoreAKeyWithoutTheClaim() {
        assertThatThrownBy(() -> repository.add("PARTNER_API:P-10")).isInstanceOf(UnsupportedOperationException.class);
    }

    private void insertKey(String key, UUID claimId, boolean confirmed, Instant receivedAt) {
        jdbc.sql("insert into received_claim (delivery_key, claim_id, received_at, confirmed) values (:key, :claimId, :receivedAt, :confirmed)")
                .param("key", key).param("claimId", claimId)
                .param("receivedAt", Timestamp.from(receivedAt)).param("confirmed", confirmed)
                .update();
    }

    private static Exchange exchangeFor(UUID claimId) {
        Exchange exchange = new DefaultExchange(new DefaultCamelContext());
        exchange.getMessage().setBody(new Claim(claimId, ClaimSource.PARTNER_API, "P", null, null, null, null, null, null, null, null));
        return exchange;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Settings {

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        DuplicateCheckProperties duplicateCheckProperties() {
            return new DuplicateCheckProperties(Duration.ofDays(90), LEASE, Duration.ofMillis(100));
        }
    }
}
