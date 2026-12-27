package com.claimbridge.duplicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.claimbridge.TestcontainersConfiguration;
import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import java.time.Clock;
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
@Import({TestcontainersConfiguration.class, ClaimKeyRepository.class, ClaimKeyRepositoryTest.FixedClock.class})
class ClaimKeyRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-27T10:00:00Z");

    @Autowired
    ClaimKeyRepository repository;

    @Autowired
    JdbcClient jdbc;

    @Test
    void storesAKeyOnlyOnce() {
        assertThat(repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-1")).isTrue();
        assertThat(repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-1")).isFalse();
    }

    @Test
    void keepsTheClaimIdOfTheFirstDelivery() {
        UUID first = UUID.randomUUID();
        repository.add(exchangeFor(first), "PARTNER_API:P-2");
        repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-2");

        assertThat(repository.firstClaimId("PARTNER_API:P-2")).contains(first);
        assertThat(repository.firstClaimId("PARTNER_API:unknown")).isEmpty();
    }

    @Test
    void reportsWhetherAKeyIsStored() {
        repository.add(exchangeFor(UUID.randomUUID()), "BROKER_FILE:B-1");

        assertThat(repository.contains("BROKER_FILE:B-1")).isTrue();
        assertThat(repository.contains("PARTNER_API:B-1")).isFalse();
    }

    @Test
    void removedKeyCanBeStoredAgain() {
        repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-3");

        assertThat(repository.remove("PARTNER_API:P-3")).isTrue();
        assertThat(repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-3")).isTrue();
    }

    @Test
    void deletesOnlyKeysReceivedBeforeTheGivenTime() {
        repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-4");

        assertThat(repository.deleteReceivedBefore(NOW)).isZero();
        assertThat(repository.deleteReceivedBefore(NOW.plusSeconds(1))).isEqualTo(1);
        assertThat(repository.contains("PARTNER_API:P-4")).isFalse();
    }

    @Test
    void storesTheReceiptTime() {
        repository.add(exchangeFor(UUID.randomUUID()), "PARTNER_API:P-5");

        Instant receivedAt = jdbc.sql("select received_at from claim_key where key = 'PARTNER_API:P-5'")
                .query(Instant.class).single();
        assertThat(receivedAt).isEqualTo(NOW);
    }

    @Test
    void cannotStoreAKeyWithoutTheClaim() {
        assertThatThrownBy(() -> repository.add("PARTNER_API:P-6")).isInstanceOf(UnsupportedOperationException.class);
    }

    private static Exchange exchangeFor(UUID claimId) {
        Exchange exchange = new DefaultExchange(new DefaultCamelContext());
        exchange.getMessage().setBody(new Claim(claimId, ClaimSource.PARTNER_API, "P", null, null, null, null, null, null, null));
        return exchange;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
