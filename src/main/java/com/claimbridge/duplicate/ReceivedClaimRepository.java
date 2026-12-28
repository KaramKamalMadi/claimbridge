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
public class ReceivedClaimRepository extends ServiceSupport implements IdempotentRepository {

    public static final String OWNED_CLAIM_ID = "claimbridge.ownedClaimId";

    private final JdbcClient jdbc;
    private final Clock clock;
    private final DuplicateCheckProperties properties;

    public ReceivedClaimRepository(JdbcClient jdbc, Clock clock, DuplicateCheckProperties properties) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.properties = properties;
    }

    @Override
    public boolean add(Exchange exchange, String key) {
        Instant now = clock.instant();
        Optional<UUID> owned = jdbc.sql("""
                        insert into received_claim (delivery_key, claim_id, received_at, confirmed)
                        values (:key, :claimId, :now, false)
                        on conflict (delivery_key) do update set received_at = excluded.received_at
                            where not received_claim.confirmed and received_claim.received_at < :leaseExpiredBefore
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
        return owned != null && jdbc.sql("update received_claim set confirmed = true where delivery_key = :key and claim_id = :claimId")
                .param("key", key)
                .param("claimId", owned)
                .update() == 1;
    }

    @Override
    public boolean remove(Exchange exchange, String key) {
        UUID owned = exchange.getProperty(OWNED_CLAIM_ID, UUID.class);
        return owned != null && jdbc.sql("delete from received_claim where delivery_key = :key and claim_id = :claimId and not confirmed")
                .param("key", key)
                .param("claimId", owned)
                .update() == 1;
    }

    public void release(Exchange exchange, String key) {
        UUID owned = exchange.getProperty(OWNED_CLAIM_ID, UUID.class);
        if (owned != null) {
            jdbc.sql("delete from received_claim where delivery_key = :key and claim_id = :claimId")
                    .param("key", key)
                    .param("claimId", owned)
                    .update();
            exchange.removeProperty(OWNED_CLAIM_ID);
        }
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
        jdbc.sql("delete from received_claim").update();
    }

    public Optional<ReceivedClaim> find(String key) {
        return jdbc.sql("select claim_id, confirmed from received_claim where delivery_key = :key")
                .param("key", key)
                .query((rs, row) -> new ReceivedClaim(rs.getObject("claim_id", UUID.class), rs.getBoolean("confirmed")))
                .optional();
    }

    public int deleteReceivedBefore(Instant cutoff) {
        return jdbc.sql("delete from received_claim where received_at < :cutoff")
                .param("cutoff", Timestamp.from(cutoff))
                .update();
    }
}
