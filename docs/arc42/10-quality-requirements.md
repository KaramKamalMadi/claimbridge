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

Each scenario names its evidence: an automated test (class and method), a measurement (10.3) or a manual
smoke test against Docker Compose with its date. "Not verified" means exactly that.

| ID | Scenario (source → stimulus → response → measure) | Verified by |
|----|---------------------------------------------------|-------------|
| R1 | A partner sends the same claim twice within a week → claimbridge publishes one event → exactly one accepted or review event per `(source, externalReference)` in normal operation. A rejected claim releases its key and can be resent corrected; after a crash delivery is at-least-once (risk 1). | `PartnerIntakeRouteTest.sameClaimTwiceGets200WithTheFirstClaimIdAndIsPublishedOnce`, `BatchIntakeRouteTest.resentFilePublishesNothingAgain`, `…sameReferenceFromAnotherChannelIsNoDuplicate`, `PartnerIntakeRouteTest.rejectedClaimCanBeSentAgainOnceFixed` |
| R2 | A broker file has 1,000 rows, 3 of them invalid → 997 continue, 3 go to `claims.rejected` → the summary shows 1,000 read and accepted + review + rejected + duplicate + dead-lettered = 1,000; no row is missing. Exception: a file that fails technically gets a `FAILED` summary with zero counts (risk 7). | `BatchIntakeRouteTest.badRowIsRejectedAndTheOthersContinue` (3 rows), `OutcomeCountStrategyTest`, `KafkaOutageTest.batchRowsThatCannotBePublishedGoToTheDeadLetterTableAndTheFileToDone`, `BatchIntakeRouteTest.rowThatFailsTechnicallyMovesTheFileToErrorWithOneFailedSummary`; 10,000 rows in the P1 measurement (10.3) |
| R3 | claimbridge is restarted in the middle of a file → the file is processed again after restart → no duplicate accepted or review events and no lost rows; an unfinished row is taken over after the 2-minute lease with its original claim ID. Rejected and dead-lettered rows are published again (they keep no key). | Lease takeover: `PartnerIntakeRouteTest.claimLeftUnfinishedByACrashIsProcessedWithItsOriginalClaimId`, `BatchIntakeRouteTest.rowStillInProgressIsRetriedUntilTheLeaseHasExpired`. The restart itself: not verified. |
| S1 | PolicyCore does not answer for 10 minutes → claims keep being accepted at intake and go to review → no claim fails because of PolicyCore. Intake latency stays below 5 s once the breaker is open; the first claims of an outage, and one trial claim every 30 s, take up to about 11 s (3 attempts with 3 s timeouts plus backoff). | `PartnerIntakeRouteTest.policyCoreOutageSendsTheClaimToReview`, `BatchIntakeRouteTest.rowDuringAPolicyCoreOutageGoesToReviewAndTheFileToDone`, `PolicyCircuitBreakerTest.opensAfterRepeatedFailuresAndThenFailsFast`; smoke test 2026-12-29: 40 ms per claim with the breaker open, 10.6 s for a slow answer before it opened. A 10-minute outage: not verified. |
| S2 | PolicyCore is back → the circuit breaker closes again → normal enrichment within 60 s without restart (after 30 s the next claim is the trial call). | `PolicyCircuitBreakerTest.closesAgainOnceTheOpenDurationHasPassedAndPolicyCoreAnswers` (1 s open duration), `PolicyLookupRouteTest.breakerStaysOpenForTheConfiguredDuration` (30 s configured); smoke test 2026-12-29: accepted again 31 s after the breaker opened. |
| T1 | An auditor asks for claim X → one query on the correlation ID → returns intake time, policy data, outcome and reason. | `PartnerIntakeRouteTest.publishedClaimIsInTheAuditTrailUnderItsCorrelationId`; smoke test 2026-12-30 with the query in 8.3. |
| C1 | A new partner format (e.g. XML) is added → one new intake route and mapper → no change to validation, enrichment or routing. | Not verified automatically. The structure supports it: both channels map to `Claim` in their own package and join at `direct:validation` (5.2). An ArchUnit test on package dependencies would make it checkable. |
| E1 | A developer changes a validation or routing rule → runs the rule unit tests (`ClaimValidatorTest`, `ClaimRouterTest`) → feedback in under 60 s without Docker. Route and integration tests need Docker (Testcontainers) and run in CI. | Measurement 10.3: 1.7 s. |
| P1 | A 10,000-row broker file → processed on a developer laptop → within 2 minutes. | Measurement 10.3: 93 s against WireMock. |

## 10.3 Measurements

Measured on 2026-12-30 on a developer laptop (WSL2, 12 cores, 23 GB RAM), the service started from the
built jar against Docker Compose (PostgreSQL, Kafka, WireMock for PolicyCore).

| Scenario | Setup | Result |
|----------|-------|--------|
| P1 | 10,000-row broker file: 9,000 accepted, 800 review (amount above limit), 200 rejected (unknown policy); one PolicyCore call and one Kafka send per row | **93 s** with `linger-ms: 0` (about 9 ms per row): target met. 155 s with Kafka's default 5 ms linger, which led to the setting. Summary: 10,000 read = 9,000 + 800 + 200. |
| E1 | `./gradlew test --tests '*ClaimValidatorTest' --tests '*ClaimRouterTest' --tests '*PolicyTest' --rerun`, Gradle daemon running, no Docker needed | 23 tests in 1.7 s (0.09 s in the tests themselves): target met. |

The P1 number depends on WireMock answering in about a millisecond; a real PolicyCore that answers in
100 ms would take about 17 minutes for the same file, since rows are processed one after another
(risk 13, arc42 11).
