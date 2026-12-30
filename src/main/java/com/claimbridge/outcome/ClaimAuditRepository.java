package com.claimbridge.outcome;

import com.claimbridge.claim.Claim;
import com.claimbridge.claim.Reason;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ClaimAuditRepository {

    private final JdbcClient jdbc;
    private final Clock clock;

    public ClaimAuditRepository(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public void store(Claim claim, String claimJson, String correlationId) {
        jdbc.sql("""
                        insert into claim_audit (claim_id, correlation_id, source, external_reference, decision,
                                                 reasons, claim, published_at)
                        values (?, ?, ?, ?, ?, ?, ?::jsonb, ?)""")
                .params(claim.claimId(), correlationId, claim.source().name(), claim.externalReference(),
                        claim.outcome().decision().name(),
                        claim.outcome().reasons().stream().map(Reason::name).collect(Collectors.joining(",")),
                        claimJson, Timestamp.from(clock.instant()))
                .update();
    }
}
