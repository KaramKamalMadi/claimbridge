# 5. Building block view

## 5.1 Level 1: containers

![Containers](../c4/images/structurizr-Containers.svg)

| Building block | Responsibility |
|----------------|----------------|
| claimbridge service | All routes: intake, translation, validation, duplicate check, enrichment, routing, events, audit. |
| claimbridge database | Received claims (duplicate check), dead letters, audit trail, batch summaries. Schema owned by the service (Flyway). |
| Broker inbox | Folder the batch route polls. |

## 5.2 Level 2: claimbridge service

![Components](../c4/images/structurizr-Components.svg)

| Component | Responsibility | Camel / Spring building block |
|-----------|----------------|-------------------------------|
| REST intake route | Accepts `POST /claims`, translates partner JSON to `Claim`, answers with the claim ID. | REST DSL, `direct:` route |
| Batch intake route | Polls the inbox, reads CSV, splits into rows, translates each row to `Claim`. | `file:`, CSV data format, Splitter |
| Validation | Checks the business rules from [8.1](08-crosscutting-concepts.md#validation-rules-and-reason-codes) and reports every failed rule as a reason code. | Spring bean called from the route |
| Duplicate check | Lets a claim through only once per source and external reference; marks a duplicate with the claim ID of the first delivery. | Idempotent Consumer, own JDBC repository ([ADR 0009](../adr/0009-own-idempotent-repository-with-first-claim-id.md)) |
| Policy enrichment | Calls PolicyCore `GetPolicy`, merges the result into the claim. | Content Enricher, CXF, Resilience4j |
| Claim router | Applies the routing rules from [1.1](01-introduction-and-goals.md) and sets the decision; the publisher picks the topic by decision. | Spring bean `ClaimRouter`; topic per decision with `toD` |
| Event publisher | Publishes the claim to the topic of its outcome; the single point every accepted, review and rejected claim passes. | `kafka:` endpoint |
| Audit | Stores a copy of every published claim and outcome without slowing the main flow. | Wire Tap from the publisher |
| Batch summary | Counts the final outcome of every row of a file as the Splitter finishes it; after the last row writes the counts to `batch_summary`. | Splitter aggregation strategy ([ADR 0012](../adr/0012-batch-summary-from-the-splitter.md)) |

The claim flows through the components as a **pipeline**: every component hands the claim to the next
one. For a broker file the Splitter sends one row at a time down this pipeline and waits until the row is
finished (published, stopped as duplicate or dead-lettered). Its aggregation strategy then sees the row's
final outcome, so the summary only ever counts final outcomes and is complete when the Splitter ends:

```java
.split(body(), new OutcomeCountStrategy())   // counts each finished row
    .bean(BrokerCsvMapper.class, "toClaim")
    .process(CorrelationId::apply)
    .to("direct:validation")
.end()
.process(this::writeSummary)                  // one row in batch_summary per file
```

Packages (by feature, not by layer):

```
com.claimbridge
├── claim        canonical model, validation, routing rules
├── intake.rest  REST routes, partner DTO and mapper
├── intake.batch file route, CSV mapping, batch summary
├── duplicate    duplicate check and its key repository
├── policycore   adapter to PolicyCore: SOAP client, enrichment, circuit breaker
├── outcome      event publishing and audit
└── support      correlation ID, clock
```

Dependency rules, enforced by `ArchitectureTest` (ArchUnit) on every build:

- `claim` (the canonical model and its rules) depends on no other package.
- Nothing outside `intake` depends on an intake channel, and the channels (`intake.rest`, `intake.batch`)
  do not know each other. A new channel is a new package that maps to `Claim` and calls `direct:validation`.
- Only `policycore` knows PolicyCore and its generated SOAP classes (anti-corruption layer).
- The packages have no dependency cycles.

### Camel routes (current state)

The table above lists the components; these routes implement them, in the order a claim passes through
the routes. The intake routes are the first stage of the same pipeline:

```
          ┌─ partner-api ─► partner-intake ─┐
intake    │                                 ├─► validation ─► duplicate-check ─► policy-enrichment ─► routing ─► claim-publisher
          └─ batch-intake (one per row) ────┘       │               │                   │                        ▲
                                                    │               └─► duplicate: stop  └── unknown policy ─────┤
                                                    └──── rejected ──────────────────────────────────────────────┘
```

| Stage | Route | From | Does | To |
|-------|-------|------|------|----|
| Intake (REST) | `partner-api` | `POST /claims` (REST DSL, JSON binding) | HTTP only: calls `partner-intake` and waits for the pipeline; answers `400` with the reasons if rejected, `200` with the first claim ID if it is a duplicate, `409` with `Retry-After: 5` while the same claim is still in progress, `503` with `Retry-After: 30` if it could not be published, else `202` with the receipt | HTTP response |
| Intake (REST) | `partner-intake` | `direct:partner-intake` | Maps the partner JSON to `Claim` (Message Translator), sets the correlation ID | `validation` |
| Intake (file) | `batch-intake` | inbox folder (`*.csv`, UTF-8) | Reads the file, checks the header, splits it into rows (Splitter), maps each row with `BrokerCsvMapper`, sets the correlation ID; counts the rows' final outcomes and writes the batch summary ([ADR 0012](../adr/0012-batch-summary-from-the-splitter.md)) | `validation` per row; file to `.done`, or `.error` if it cannot be read or a row fails technically; rows that cannot be published go to `dead-letter` |
| Processing | `validation` | `direct:validation` | `ClaimValidator`: all business rules, rejected claims get every reason code ([ADR 0008](../adr/0008-business-validation-with-reason-codes.md)) | rejected → `claim-publisher`, valid → `duplicate-check` |
| Processing | `duplicate-check` | `direct:duplicate-check` | Idempotent Consumer on `source:externalReference` with `ReceivedClaimRepository` (table `received_claim`) ([ADR 0009](../adr/0009-own-idempotent-repository-with-first-claim-id.md)); the key is confirmed once the claim is published; a repeat of a confirmed key is stopped, a repeat of a key still in progress fails with `ClaimInProgressException` | new → `policy-enrichment` (a rejected result releases the key); duplicate → stops (REST `200` with the first claim ID); in progress → REST `409`, broker row retried |
| Processing | `policy-enrichment` | `direct:policy-enrichment` | Content Enricher: calls `policy-lookup` and merges the result into the claim: policy found → added; `PolicyNotFound` → rejected `UNKNOWN_POLICY`; unavailable → review `POLICY_CHECK_PENDING` ([ADR 0004](../adr/0004-soap-client-with-camel-cxf.md)) | rejected → `claim-publisher`, else `routing` |
| Processing | `policy-lookup` | `direct:policy-lookup` | Circuit Breaker (Resilience4j) around `policy-call`; open after repeated failures, fallback "unavailable" ([ADR 0010](../adr/0010-policycore-resilience-with-camel-circuit-breaker.md)) | `policy-call`, or the fallback |
| Processing | `policy-call` | `direct:policy-call` | SOAP call `cxf:bean:policyCore` (POJO mode, generated client, 3 s timeout), `PolicyCoreMapper` to the canonical `Policy`; technical errors are retried 2× with exponential backoff; `PolicyNotFound` is an answer and not retried. Returns a `PolicyLookup` (found / not found) | back to the circuit breaker |
| Processing | `routing` | `direct:routing` | `ClaimRouter`: loss outside the coverage → rejected; amount above limit or late report → review (added to a `POLICY_CHECK_PENDING` from enrichment); else accepted | `claim-publisher` |
| Housekeeping | `received-claim-cleanup` | timer, hourly | Deletes received claims older than the retention (90 days) | – |
| Output | `claim-publisher` | `direct:publish` | Single end of the pipeline: sends a copy of the exchange to `claim-event` and waits for the result, so the claim stays the body; turns a Kafka failure into `EventNotPublishedException`; after a successful send a Wire Tap hands a copy to `audit`; logs decision and reasons | `claim-event`, `audit` |
| Output | `claim-event` | `direct:claim-event` | Marshals the claim to JSON, key = claim ID, only the `X-Correlation-Id` header ([ADR 0011](../adr/0011-claim-events-on-kafka-with-camel-kafka.md)) | Kafka `claims.accepted` / `claims.review` / `claims.rejected` |
| Output | `audit` | `direct:audit` (Wire Tap, own thread) | Stores the published claim in `claim_audit`: claim ID, correlation ID, source, reference, decision, reasons, the claim as JSON; a failed write is logged and does not affect the claim | – |
| Output | `dead-letter` | `direct:dead-letter` | Stores a broker row whose event could not be published in the table `dead_letter` (claim ID, correlation ID, topic, the event as JSON, error) | – |

- **Why the REST intake has two routes:** `partner-api` knows HTTP, `partner-intake` only the translation.
  The rest of the pipeline attaches to `partner-intake` and can be tested with `AdviceWith` without HTTP
  ([ADR 0007](../adr/0007-rest-intake-with-camel-rest-dsl.md)).
- **How the pipeline grows:** it was built end to end first and grew inward (duplicate check, then policy
  enrichment), then got its resilience (timeouts, retries, circuit breaker); the publisher sends to Kafka,
  with a dead letter table for broker rows that cannot be published; finally the batch summary, the audit
  Wire Tap, metrics and the correlation ID in the logs were added.
