# 10. Quality requirements

## 10.1 Quality tree

Root → quality goal (priority from [section 1.2](01-introduction-and-goals.md)) → what the goal means → testable scenario ([10.2](#102-quality-scenarios)).

```mermaid
flowchart LR
    Q((claimbridge<br/>quality))

    Q --> REL[1 Reliability]
    REL --> REL1[No duplicates] --> R1([R1])
    REL --> REL2[No lost claims] --> R2([R2])
    REL --> REL3[Recoverability] --> R3([R3])

    Q --> RES[2 Resilience]
    RES --> RES1[Fault tolerance] --> S1([S1])
    RES --> RES2[Self-healing] --> S2([S2])

    Q --> TRA[3 Traceability]
    TRA --> TRA1[Accountability] --> T1([T1])

    Q --> CHA[4 Changeability]
    CHA --> CHA1[Modifiability] --> C1([C1])

    Q --> TES[5 Testability]
    TES --> TES1[Fast rule tests] --> E1([E1])

    Q --> PER[Performance<br/>not a top goal]
    PER --> PER1[Time behaviour] --> P1([P1])
```

```
claimbridge quality
├── 1 Reliability
│   ├── No duplicates ............ R1 same claim sent twice
│   ├── No lost claims ........... R2 1,000 rows in, 1,000 counted
│   └── Recoverability ........... R3 restart in the middle of a file
├── 2 Resilience
│   ├── Fault tolerance .......... S1 PolicyCore down for 10 minutes
│   └── Self-healing ............. S2 PolicyCore back, breaker closes
├── 3 Traceability
│   └── Accountability ........... T1 auditor asks for claim X
├── 4 Changeability
│   └── Modifiability ............ C1 new partner format (XML)
├── 5 Testability
│   └── Fast rule tests .......... E1 rule change tested < 60 s, no Docker
└── Performance (not a top goal)
    └── Time behaviour ........... P1 10,000 rows in < 2 minutes
```

Sub-branch names follow ISO 25010 where one fits (recoverability, fault tolerance, accountability, modifiability, time behaviour).

## 10.2 Quality scenarios

| ID | Scenario (source → stimulus → response → measure) |
|----|---------------------------------------------------|
| R1 | A partner sends the same claim twice within a week → claimbridge publishes one event → exactly one event per `(source, externalReference)`. |
| R2 | A broker file has 1,000 rows, 3 of them invalid → 997 continue, 3 go to `claims.rejected` → the summary shows 1,000 read and accepted + review + rejected + duplicate + dead-lettered = 1,000; no row is missing. |
| R3 | claimbridge is restarted in the middle of a file → the file is processed again after restart → no duplicate events (R1) and no lost rows. |
| S1 | PolicyCore does not answer for 10 minutes → claims keep being accepted at intake and go to review → no claim fails because of PolicyCore; intake latency stays below 5 s. |
| S2 | PolicyCore is back → the circuit breaker closes again → normal enrichment within 60 s without restart. |
| T1 | An auditor asks for claim X → one query on the correlation ID → returns intake time, policy data, outcome and reason. |
| C1 | A new partner format (e.g. XML) is added → one new intake route and mapper → no change to validation, enrichment or routing. |
| E1 | A developer changes a validation or routing rule → runs the rule unit tests (`ClaimValidatorTest`, `ClaimRouterTest`) → feedback in under 60 s without Docker. Route and integration tests need Docker (Testcontainers) and run in CI. |
| P1 | A 10,000-row broker file → processed on a developer laptop → within 2 minutes. |
