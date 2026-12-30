# claimbridge

An insurance claims integration hub built with Spring Boot 4.1 and Apache Camel 4.22.

claimbridge takes first notices of loss from two channels, partner systems (REST, one claim per request)
and insurance brokers (CSV files with many claims), translates both into one canonical claim, validates
it, stops duplicates, enriches it with policy data from a legacy SOAP system and publishes the outcome
(accepted, review, rejected) as an event to Kafka.

![System context](docs/c4/images/structurizr-SystemContext.svg)

## What the code shows

| Integration concern | Where |
|---------------------|-------|
| One canonical model for all channels (Message Translator) | `claim.Claim`, `intake.rest.PartnerClaimMapper`, `intake.batch.BrokerCsvMapper` |
| REST intake with OpenAPI, status codes per outcome | `intake.rest.PartnerIntakeRoutes` (Camel REST DSL) |
| Broker files: Splitter, per-file summary from the Splitter's aggregation strategy | `intake.batch.BatchIntakeRoutes`, `OutcomeCountStrategy` |
| Business rules as plain Java with reason codes | `claim.ClaimValidator`, `claim.ClaimRouter` |
| Duplicate check that keeps the first claim ID and survives crashes (Idempotent Consumer) | `duplicate.DuplicateCheckRoutes`, `ReceivedClaimRepository` |
| WSDL-first SOAP client, Content Enricher | `policycore.PolicyEnrichmentRoutes`, code generated from `src/main/resources/wsdl/policycore.wsdl` |
| Timeout, retry, circuit breaker with review as fallback | `policycore.PolicyEnrichmentRoutes` (Resilience4j) |
| Events on Kafka, Dead Letter Channel, Wire Tap to an audit table | `outcome.ClaimPublisherRoutes`, `outcome.AuditRoutes` |
| Metrics and the correlation ID in the logs | `application.yml` (`camel.mdc`, Actuator, Prometheus) |

The flow: `partner-api` / `batch-intake` → `validation` → `duplicate-check` → `policy-enrichment` →
`routing` → `claim-publisher` → Kafka. Every route is listed in
[arc42 section 5](docs/arc42/05-building-block-view.md).

## Quick start

Requires Docker and a JDK to start Gradle (the Gradle toolchain downloads JDK 21 if it is missing).

```bash
docker compose up -d --wait   # PostgreSQL :5433, Kafka :9092, Kafka UI :8081, PolicyCore mock :8089
./gradlew bootRun             # the service on http://localhost:8080
```

In a second terminal:

```bash
curl -i localhost:8080/claims -H 'Content-Type: application/json' -H 'X-Correlation-Id: demo-1' \
  -d '{"claimNumber":"P-1","policyNo":"POL-12345678","dateOfLoss":"2026-12-20","category":"water","amount":{"value":1250,"currency":"EUR"}}'
mkdir -p data/inbox && cp examples/broker-claims.csv data/inbox/
```

The REST claim is answered with `202` and a claim ID. The example broker file has one row per outcome:
accepted, review (amount above 2,000 EUR), rejected (unknown policy), rejected (amount missing) and review
because the simulated PolicyCore is down (`POL-00000503`). The example dates are fixed, so after about
mid-January 2027 the rows also get the review reason `LATE_REPORT` (reported more than 30 days after the
loss).

Where to look:

| What | Where |
|------|-------|
| The events | Kafka UI on http://localhost:8081, topics `claims.accepted`, `claims.review`, `claims.rejected` |
| Audit trail, batch summary, dead letters | PostgreSQL `localhost:5433`, database, user and password `claimbridge`: tables `claim_audit`, `batch_summary`, `dead_letter` |
| The file | `data/inbox/.done` (or `.error` if it cannot be read) |
| Metrics | `curl localhost:8080/actuator/prometheus \| grep claimbridge_` |
| Logs with the correlation ID | the `bootRun` console, e.g. `[demo-1]`; JSON logs with `./gradlew bootRun --args='--spring.profiles.active=json-logs'` |
| The API | OpenAPI document at http://localhost:8080/api-doc |

The PolicyCore mock answers by policy number (unknown, cancelled, down, slow, …):
[`wiremock/policycore/README.md`](wiremock/policycore/README.md).

Stop everything with Ctrl+C in the `bootRun` terminal and `docker compose stop`.

## Tests

```bash
./gradlew build                                             # all tests, needs Docker
./gradlew test --tests '*ClaimValidatorTest' --tests '*ClaimRouterTest'   # rule tests, no Docker, about 2 s
```

- Unit tests for mapping, validation and routing rules run without Spring and Docker; `ArchitectureTest`
  (ArchUnit) enforces the package dependency rules.
- Route tests start the whole application against PostgreSQL, Kafka and WireMock in containers
  (Testcontainers), send claims over HTTP or drop files into a temporary inbox, and read the events back from
  Kafka and the tables.
- Each quality scenario in [arc42 section 10](docs/arc42/10-quality-requirements.md) names the test or
  measurement that backs it, or says that nothing does. Example: a 10,000-row broker file takes 93 s on a
  laptop.

[GitHub Actions](.github/workflows/ci.yml) runs `./gradlew build` on every push to `main` and every pull
request.

## Documentation

- [Architecture documentation (arc42)](docs/arc42/README.md): goals, context, building blocks, runtime
  scenarios, error handling, quality scenarios with evidence, risks
- [Architecture decisions (ADR 0001–0012)](docs/adr/README.md)
- [C4 model (Structurizr DSL)](docs/c4/README.md): system context, containers, components, local deployment

## Repository

```
src/main/java/com/claimbridge
├── claim          canonical model, validation and routing rules
├── intake.rest    REST intake, partner JSON
├── intake.batch   broker CSV files, batch summary
├── duplicate      duplicate check and its repository
├── policycore     adapter to PolicyCore: SOAP client, enrichment, circuit breaker
├── outcome        Kafka publishing, dead letters, audit
└── support        correlation ID, clock
src/main/resources  application.yml, Flyway migrations V1–V6, policycore.wsdl
wiremock/policycore PolicyCore simulation (used by Compose and the tests)
examples            example broker file
docs                arc42, ADRs, C4
```

## Status and known limits

All planned features are built. Not built: a container image for the service (it runs with Gradle or
`java -jar`), a replay for dead letters, and a retention limit for personal data in the audit and dead
letter tables. Broker rows are processed one after another, so throughput depends on PolicyCore's answer
time. These and the other open points are listed in
[arc42 section 11](docs/arc42/11-risks-and-technical-debt.md).

## Stack

Java 21 · Spring Boot 4.1 · Apache Camel 4.22 (REST DSL, CXF, Kafka, Resilience4j, Micrometer) · PostgreSQL 17
with Flyway · Apache Kafka 4.4 · Testcontainers · WireMock · Gradle · Docker Compose · GitHub Actions
