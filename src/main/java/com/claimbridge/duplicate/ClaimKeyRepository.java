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

    public static final String OWNED_CLAIM_ID = "claimbridge.ownedClaimId";

    private final JdbcClient jdbc;
    private final Clock clock;
    private final DuplicateCheckProperties properties;

    public ClaimKeyRepository(JdbcClient jdbc, Clock clock, DuplicateCheckProperties properties) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.properties = properties;
    }

    @Override
    public boolean add(Exchange exchange, String key) {
        Instant now = clock.instant();
        Optional<UUID> owned = jdbc.sql("""
                        insert into claim_key (key, claim_id, received_at, confirmed)
                        values (:key, :claimId, :now, false)
                        on conflict (key) do update set received_at = excluded.received_at
                            where not claim_key.confirmed and claim_key.received_at < :leaseExpiredBefore
                        returning claim_id""")
                .param("key", key)
                .param("claimId", exchange.getMessage().getBody(Claim.class).claimId())
                .param("now", Timestamp.from(now))
                .param("leaseExpiredBefore", Timestamp.from(now.minus(properties.lease())))
                .query(UUID.class)
                .optional();
        owned.ifPresent(claimId -> exchange.setProperty(OWNED_CLAIM_ID, claimId));
        return owned.isPresent();
    }

    @Override
    public boolean confirm(Exchange exchange, String key) {
        UUID owned = exchange.getProperty(OWNED_CLAIM_ID, UUID.class);
        return owned != null && jdbc.sql("update claim_key set confirmed = true where key = :key and claim_id = :claimId")
                .param("key", key)
                .param("claimId", owned)
                .update() == 1;
    }

    @Override
    public boolean remove(Exchange exchange, String key) {
        UUID owned = exchange.getProperty(OWNED_CLAIM_ID, UUID.class);
        return owned != null && jdbc.sql("delete from claim_key where key = :key and claim_id = :claimId and not confirmed")
                .param("key", key)
                .param("claimId", owned)
                .update() == 1;
    }

    @Override
    public boolean add(String key) {
        throw new UnsupportedOperationException("A claim key is stored together with its claim ID; use add(exchange, key)");
    }

    @Override
    public boolean contains(String key) {
        return find(key).isPresent();
    }

    @Override
    public boolean remove(String key) {
        throw new UnsupportedOperationException("Only the delivery that stored a key may remove it; use remove(exchange, key)");
    }

    @Override
    public boolean confirm(String key) {
        throw new UnsupportedOperationException("Only the delivery that stored a key may confirm it; use confirm(exchange, key)");
    }

    @Override
    public void clear() {
        jdbc.sql("delete from claim_key").update();
    }

    public Optional<ClaimKey> find(String key) {
        return jdbc.sql("select claim_id, confirmed from claim_key where key = :key")
                .param("key", key)
                .query((rs, row) -> new ClaimKey(rs.getObject("claim_id", UUID.class), rs.getBoolean("confirmed")))
                .optional();
    }

    public int deleteReceivedBefore(Instant cutoff) {
        return jdbc.sql("delete from claim_key where received_at < :cutoff")
                .param("cutoff", Timestamp.from(cutoff))
                .update();
    }
}
