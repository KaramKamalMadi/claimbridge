# 10. Quality requirements

## 10.1 Quality tree

- **Reliability**: R1, R2, R3
- **Resilience**: S1, S2
- **Traceability**: T1
- **Changeability**: C1
- **Testability**: E1
- **Performance** (lower priority): P1

## 10.2 Quality scenarios

| ID | Scenario (source → stimulus → response → measure) |
|----|---------------------------------------------------|
| R1 | A partner sends the same claim twice within a week → claimbridge publishes one event → exactly one event per `(source, externalReference)`. |
| R2 | A broker file has 1,000 rows, 3 of them invalid → 997 continue, 3 go to `claims.rejected` → the summary shows 1,000 read and accepted + review + rejected + duplicate = 1,000; no row is missing. |
| R3 | claimbridge is restarted in the middle of a file → the file is processed again after restart → no duplicate events (R1) and no lost rows. |
| S1 | PolicyCore does not answer for 10 minutes → claims keep being accepted at intake and go to review → no claim fails because of PolicyCore; intake latency stays below 5 s. |
| S2 | PolicyCore is back → the circuit breaker closes again → normal enrichment within 60 s without restart. |
| T1 | An auditor asks for claim X → one query on the correlation ID → returns intake time, policy data, outcome and reason. |
| C1 | A new partner format (e.g. XML) is added → one new intake route and mapper → no change to validation, enrichment or routing. |
| E1 | A developer changes a routing rule → runs the route tests → feedback in under 60 s without Docker. |
| P1 | A 10,000-row broker file → processed on a developer laptop → within 2 minutes. |
