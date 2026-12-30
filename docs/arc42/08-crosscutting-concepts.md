# 8. Crosscutting concepts

## 8.1 Canonical claim model

| Field | Type | Notes |
|-------|------|-------|
| `claimId` | UUID | Assigned by claimbridge at intake |
| `source` | enum `PARTNER_API`, `BROKER_FILE` | Channel |
| `externalReference` | string | Sender's own claim number; with `source` the duplicate-check key |
| `policyNumber` | string | Format `POL-` + 8 digits |
| `lossDate` | date | Not in the future |
| `reportedAt` | timestamp | When claimbridge received it |
| `lossType` | enum `WATER`, `FIRE`, `STORM`, `THEFT`, `GLASS`, `OTHER` | |
| `claimedAmount` | decimal + currency (EUR) | > 0 |
| `description` | string, max 2,000 chars | |
| `policy` | `policyNumber`, `holderName`, `product`, `status` (`ACTIVE`, `CANCELLED`), `coverageStart`, `coverageEnd` (empty = open) | Filled by the policy enrichment from PolicyCore |
| `outcome` | `decision` (`ACCEPTED`, `REVIEW`, `REJECTED`) + list of reason codes | Empty until validation rejects, the policy check decides (`UNKNOWN_POLICY`, `POLICY_CHECK_PENDING`) or the router decides |

### Channel mappings (Message Translator)

Each intake translates its own format; the mapper never rejects. Values it cannot map become empty
and are reported by validation, so the caller gets every business problem at once.

Before mapping, the partner JSON binding answers `400` when the body is missing, is not JSON, or a field
has the wrong type (date not ISO `yyyy-MM-dd`, amount not a number). Unknown fields are ignored, so a
partner can add fields without breaking the integration.

| Partner JSON | Canonical field | Rule |
|--------------|-----------------|------|
| – | `claimId` | new UUID |
| – | `source` | `PARTNER_API` |
| `claimNumber` | `externalReference` | as is |
| `policyNo` | `policyNumber` | as is |
| `dateOfLoss` (ISO date) | `lossDate` | as is |
| – | `reportedAt` | time of receipt |
| `category` | `lossType` | case-insensitive enum name; unknown → empty |
| `amount.value`, `amount.currency` | `claimedAmount` | missing `amount` → empty |
| `description` | `description` | as is |

| Broker CSV column | Canonical field | Rule |
|-------------------|-----------------|------|
| – | `claimId` | new UUID |
| – | `source` | `BROKER_FILE` |
| `broker_ref` | `externalReference` | trimmed; blank → empty |
| `policy_no` | `policyNumber` | trimmed |
| `loss_date` (`dd.MM.yyyy`) | `lossDate` | other formats → empty |
| – | `reportedAt` | time the row is read |
| `loss_type` (German) | `lossType` | Leitungswasser → `WATER`, Feuer → `FIRE`, Sturm → `STORM`, Diebstahl → `THEFT`, Glas → `GLASS`, Sonstiges → `OTHER`; case-insensitive; unknown → empty |
| `amount_eur` (`1.250,50`) | `claimedAmount` | German decimal comma, optional thousands dots, optional minus sign (kept, so validation reports `INVALID_AMOUNT`), currency EUR; unreadable → empty |
| `description` | `description` | blank → empty |

In CSV everything is text, so the mapper cannot fail on types; validation reports what stayed empty.

### Validation rules and reason codes

Validation checks every rule and reports all failures together. Each failure is a reason code the
sender can act on.

| Rule | Reason code |
|------|-------------|
| `externalReference` present | `MISSING_REFERENCE` |
| `policyNumber` is `POL-` + 8 digits | `INVALID_POLICY_NUMBER` |
| `lossDate` present | `MISSING_LOSS_DATE` |
| `lossDate` not after today (Europe/Berlin) | `LOSS_DATE_IN_FUTURE` |
| `lossType` present and known | `MISSING_LOSS_TYPE` |
| `claimedAmount` present | `MISSING_AMOUNT` |
| `claimedAmount` > 0 | `INVALID_AMOUNT` |
| currency is EUR | `UNSUPPORTED_CURRENCY` |
| `description` at most 2,000 characters | `DESCRIPTION_TOO_LONG` |

After validation, the policy check and the router add their own codes:

| Rule | Reason code | Decision |
|------|-------------|----------|
| PolicyCore knows the policy number (no `PolicyNotFound` fault) | `UNKNOWN_POLICY` | rejected |
| Loss date within the coverage period (start and end inclusive, open end allowed); a `CANCELLED` policy without end date covers nothing | `POLICY_NOT_ACTIVE` | rejected; overrides the review rules, since review cannot create coverage |
| Amount at most 2,000 EUR | `AMOUNT_ABOVE_LIMIT` | review |
| Reported at most 30 days after the loss | `LATE_REPORT` | review |
| PolicyCore answered (after retries, breaker closed) | `POLICY_CHECK_PENDING` | review; the other review rules still add their codes |

## 8.2 Error handling

| Error | Handling | Result |
|-------|----------|--------|
| Business validation fails | No retry | `claims.rejected` with all reason codes; REST caller gets `400` with the same codes |
| Policy unknown (SOAP fault `PolicyNotFound`) | No retry | `claims.rejected`, reason `UNKNOWN_POLICY` |
| PolicyCore timeout / 5xx / SOAP fault other than `PolicyNotFound` | 3 s timeout per attempt, retry 2× with exponential backoff (500 ms, 1 s); circuit breaker opens after repeated failures ([ADR 0010](../adr/0010-policycore-resilience-with-camel-circuit-breaker.md)) | Fallback: `claims.review`, reason `POLICY_CHECK_PENDING`; REST caller gets `202`, the broker file moves to `.done` |
| PolicyCore returns a policy without status or coverage start | No retry (the same answer would come again) | `UnexpectedPolicyDataException`; handled like an outage (review, `POLICY_CHECK_PENDING`) |
| Kafka unavailable | Retries by the Kafka producer: up to 5 s waiting for the broker (`max-block-ms`) plus up to 15 s delivery (`delivery-timeout-ms`), not by Camel ([ADR 0011](../adr/0011-claim-events-on-kafka-with-camel-kafka.md)) | The duplicate-check key is released. Broker row: Dead Letter Channel, the row is stored in the table `dead_letter` with its event and the error, the other rows continue and the file moves to `.done`. REST caller: `503` with `Retry-After: 30` and no dead letter, since the caller resends |
| Database unavailable | No retry | REST caller gets `500` and can resend; the broker file moves to `.error` (risk 7); its `FAILED` summary is only written if the database answers again |
| Unparsable CSV file (required columns missing, broken CSV syntax) | No retry | File moves to `.error`; `batch_summary` gets a row with status `FAILED` and the error |

Rule: business errors are answered; PolicyCore and Kafka errors are retried; other technical errors fail
visibly (HTTP `5xx`, file to `.error`); nothing is dropped silently.

Errors are handled where a message enters: the entry routes (`partner-api`, `batch-intake`) have the
error handling, the internal `direct:` routes run with `noErrorHandler()`, except `policy-call` (its own retries) and `audit`
(its own thread, logs failures). Otherwise the internal route's
default error handler would mark the exception as handled and the entry route could neither answer with
the right status nor retry.

## 8.3 Traceability

- Every claim gets a correlation ID: the partner's `X-Correlation-Id` header if given and not blank, otherwise the `claimId`.
- Other request headers are dropped at intake, so they neither come back in the response nor travel with the claim.
  The REST response returns it in the `X-Correlation-Id` header and in the receipt body.
- The ID travels as a Camel header, is sent as Kafka header and stored in the audit table.
- `camel-mdc` (`camel.mdc.custom-exchange-headers: X-Correlation-Id`) puts it into the logging MDC while
  Camel routes the claim. The default log pattern shows it in brackets:
  `… [task-1] [corr-123] claim-publisher : Claim … ACCEPTED`. A test checks that the lines of broker rows
  never carry another claim's ID; for that the Kafka send is synchronous, since camel-mdc does not clean up
  reliably when routing continues on another thread.
- Lines that belong to no single claim (startup, reading a file, the file's summary) have no correlation
  ID (`[]`). Library lines written while a claim is routed carry that claim's ID, e.g. the Kafka client's
  configuration dump when the first claim creates the producer. If the audit write fails, its error line names the claim ID.
- With the profile `json-logs` the console writes JSON (Spring Boot structured logging, ECS format) with the
  ID as field `X-Correlation-Id`, so a log platform can search the lines of one claim.

The audit trail (`claim_audit`) answers "where is claim X and why?" (scenario T1) with one query:

```sql
select published_at, decision, reasons, claim->>'reportedAt' as reported_at, claim->'policy' as policy
from claim_audit
where correlation_id = 'corr-123';
```

It holds every **published** claim. A duplicate is not published again (its first delivery is in the
audit). A broker row that could not be published is in `dead_letter`; a REST claim that could not be
published was answered with `503` and is in neither table.

## 8.4 Configuration

All environment-specific values (URLs, topics, thresholds such as the 2,000 EUR review limit) are
configuration properties with defaults in `application.yml` and overrides by environment variables; the
`claimbridge.*` groups are bound to `@ConfigurationProperties` records.

```yaml
claimbridge:
  intake:
    inbox: data/inbox              # folder polled for broker CSV files
  duplicate-check:
    retention: 90d                 # keys older than this are deleted (hourly)
    lease: 2m                      # an unconfirmed key older than this is taken over (crash recovery)
    retry-delay: 30s               # broker row waiting for a claim still in progress
  policycore:
    url: http://localhost:8089/policycore
    timeout: 3s                    # connect and receive timeout per attempt
    retries: 2                     # technical errors only; PolicyNotFound is never retried
    retry-delay: 500ms             # doubled on each retry
    circuit-breaker:
      failure-rate: 50             # % of the last calls that failed …
      sliding-window: 10           # … counted over this many calls …
      minimum-calls: 5             # … once at least this many were made
      open-duration: 30s           # fail fast this long, then one trial call
  events:
    accepted-topic: claims.accepted
    review-topic: claims.review
    rejected-topic: claims.rejected
  routing:
    review-amount-limit: 2000      # EUR; above this a claim goes to review
    max-reporting-delay: 30d       # reported later than this after the loss → review
```

The Kafka client is configured under `camel.component.kafka` (`brokers`, default `localhost:9092`, and the
producer timeouts `max-block-ms` 5 s, `request-timeout-ms` 5 s, `delivery-timeout-ms` 15 s; `synchronous: true`
and `linger-ms: 0`, see [ADR 0011](../adr/0011-claim-events-on-kafka-with-camel-kafka.md)).

Override example: `CLAIMBRIDGE_ROUTING_REVIEWAMOUNTLIMIT=5000` (dots become `_`, dashes are dropped).

The four `claimbridge.*` records are `@Validated` (Bean Validation): a missing or invalid value stops the
startup with a message that names the field, the rejected value and the rule, for example
`Field error in object 'claimbridge.policycore' on field 'retries': rejected value [-1]`. Without this,
`retries: -1` would make Camel retry forever, `duplicate-check.retry-delay: 0s` would divide by zero at
startup, and a missing `review-amount-limit` would only fail at the first claim
(`ConfigurationValidationTest`).

## 8.5 Testing

| Level | Tool | What |
|-------|------|------|
| Unit | JUnit, AssertJ | Mapping, validation, routing rules; no Spring, no Docker |
| Architecture | ArchUnit (`ArchitectureTest`) | Package dependency rules from 5.2; no Docker |
| Route | `@CamelSpringBootTest`, `AdviceWith`, `MockEndpoint` | The pipeline in the running application; a mock at the end of the publisher records every published claim |
| Integration | Testcontainers (PostgreSQL, Kafka, WireMock) | Whole flow against real infrastructure; tests read the events back from Kafka (`ClaimEvents`) |
| Contract (compile time) | WSDL in the repository, generated client; `CodegenVersionTest` | The client matches the WSDL; the WireMock answers are written by hand and not checked against the WSDL |

CI (GitHub Actions) runs all levels on every push to `main` and every pull request. The `@SpringBootTest` classes import three test
configurations (`KafkaOutageTest` leaves out Kafka and points the producer at an unreachable broker): `TestcontainersConfiguration` starts `postgres:17` and connects the application to it
(`@ServiceConnection`; Flyway creates the schema exactly as in production), `PolicyCoreMockConfiguration`
starts WireMock with the PolicyCore mappings, `KafkaTestConfiguration` starts `apache/kafka:4.4.0`.

## 8.6 Observability

Spring Boot Actuator health (including Camel route status), Micrometer metrics in Prometheus format at
`/actuator/prometheus`:

| Metric | Source | Shows |
|--------|--------|-------|
| `camel_exchanges_total`, `camel_exchanges_failed_total`, `camel_route_policy_seconds` per `routeId` | `camel-micrometer` route policy | Throughput, errors and processing time per route |
| `claimbridge_claims_published_total{decision}` | publisher | Published claims per decision (`ACCEPTED`, `REVIEW`, `REJECTED`) |
| `jvm_*`, `hikaricp_*` | Spring Boot | Memory, threads, database connection pool |

Metrics are **pulled**: a Prometheus server (run by operations, not part of this repository) scrapes
`/actuator/prometheus` every 15–30 s. claimbridge needs no
address or credentials of the monitoring system, and a failed scrape is itself an alert signal.
Distributed traces pushed over OTLP to an OpenTelemetry Collector are a possible later extension.
