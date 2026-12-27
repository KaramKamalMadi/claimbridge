package com.claimbridge.duplicate;

import com.claimbridge.claim.Claim;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.apache.camel.Exchange;
import org.apache.camel.spi.IdempotentRepository;
import org.apache.camel.support.service.ServiceSupport;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ClaimKeyRepository extends ServiceSupport implements IdempotentRepository {

    private final JdbcClient jdbc;
    private final Clock clock;

    public ClaimKeyRepository(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public boolean add(Exchange exchange, String key) {
        UUID claimId = exchange.getMessage().getBody(Claim.class).claimId();
        return jdbc.sql("""
                        insert into claim_key (key, claim_id, received_at) values (:key, :claimId, :receivedAt)
                        on conflict (key) do nothing""")
                .param("key", key)
                .param("claimId", claimId)
                .param("receivedAt", Timestamp.from(clock.instant()))
                .update() == 1;
    }

    @Override
    public boolean add(String key) {
        throw new UnsupportedOperationException("A claim key is stored together with its claim ID; use add(exchange, key)");
    }

    @Override
    public boolean contains(String key) {
        return firstClaimId(key).isPresent();
    }

    @Override
    public boolean remove(String key) {
        return jdbc.sql("delete from claim_key where key = :key").param("key", key).update() == 1;
    }

    @Override
    public boolean confirm(String key) {
        return true;
    }

    @Override
    public void clear() {
        jdbc.sql("delete from claim_key").update();
    }

    public Optional<UUID> firstClaimId(String key) {
        return jdbc.sql("select claim_id from claim_key where key = :key")
                .param("key", key)
                .query(UUID.class)
                .optional();
    }

    public int deleteReceivedBefore(Instant cutoff) {
        return jdbc.sql("delete from claim_key where received_at < :cutoff")
                .param("cutoff", Timestamp.from(cutoff))
                .update();
    }
}
