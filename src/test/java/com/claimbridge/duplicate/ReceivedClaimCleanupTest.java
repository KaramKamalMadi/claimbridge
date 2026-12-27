package com.claimbridge.duplicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class ReceivedClaimCleanupTest {

    private static final Instant NOW = Instant.parse("2026-12-27T10:00:00Z");

    @Test
    void deletesReceivedClaimsOlderThanTheRetention() {
        ReceivedClaimRepository repository = mock(ReceivedClaimRepository.class);
        when(repository.deleteReceivedBefore(Instant.parse("2026-09-28T10:00:00Z"))).thenReturn(3);
        ReceivedClaimCleanup cleanup = new ReceivedClaimCleanup(repository,
                new DuplicateCheckProperties(Duration.ofDays(90), Duration.ofMinutes(2), Duration.ofSeconds(30)), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(cleanup.deleteExpired()).isEqualTo(3);
    }
}
