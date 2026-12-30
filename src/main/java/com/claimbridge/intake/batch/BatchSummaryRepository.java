package com.claimbridge.intake.batch;

import java.sql.Timestamp;
import java.time.Clock;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BatchSummaryRepository {

    private final JdbcClient jdbc;
    private final Clock clock;

    public BatchSummaryRepository(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public void done(String fileName, BatchCounts counts) {
        insert(fileName, "DONE", counts, null);
    }

    public void failed(String fileName, String error) {
        insert(fileName, "FAILED", BatchCounts.none(), error);
    }

    private void insert(String fileName, String status, BatchCounts counts, String error) {
        jdbc.sql("""
                        insert into batch_summary (file_name, status, rows_read, accepted, review, rejected,
                                                   duplicate, dead_lettered, error, finished_at)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(fileName, status, counts.read(), counts.accepted(), counts.review(), counts.rejected(),
                        counts.duplicate(), counts.deadLettered(), error, Timestamp.from(clock.instant()))
                .update();
    }
}
