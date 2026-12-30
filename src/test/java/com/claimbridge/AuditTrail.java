package com.claimbridge;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class AuditTrail {

    private AuditTrail() {
    }

    public static List<Map<String, Object>> awaitEntries(JdbcClient jdbc, String column, String value) throws InterruptedException {
        List<Map<String, Object>> entries = List.of();
        for (int attempt = 0; attempt < 50 && entries.isEmpty(); attempt++) {
            Thread.sleep(100);
            entries = jdbc.sql("select claim_id, correlation_id, source, external_reference, decision, reasons,"
                            + " claim::text as claim, published_at from claim_audit where " + column + " = ?")
                    .param(value).query().listOfRows();
        }
        return entries;
    }
}
