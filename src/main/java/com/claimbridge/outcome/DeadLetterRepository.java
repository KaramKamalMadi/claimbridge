package com.claimbridge.outcome;

import com.claimbridge.claim.Claim;
import java.sql.Timestamp;
import java.time.Clock;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class DeadLetterRepository {

    private final JdbcClient jdbc;
    private final EventProperties events;
    private final Clock clock;

    public DeadLetterRepository(JdbcClient jdbc, EventProperties events, Clock clock) {
        this.jdbc = jdbc;
        this.events = events;
        this.clock = clock;
    }

    public void store(Claim claim, String payload, String correlationId, Throwable error) {
        jdbc.sql("""
                        insert into dead_letter
                            (claim_id, correlation_id, source, external_reference, topic, payload, error, failed_at)
                        values (?, ?, ?, ?, ?, ?::jsonb, ?, ?)""")
                .params(claim.claimId(), correlationId, claim.source().name(), claim.externalReference(),
                        events.topicFor(claim), payload, String.valueOf(error), Timestamp.from(clock.instant()))
                .update();
    }
}
