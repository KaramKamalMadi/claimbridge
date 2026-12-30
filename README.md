# claimbridge

An insurance claims integration hub built with Spring Boot and Apache Camel.

claimbridge accepts claims from partner systems (REST), broker batch files (CSV) and enriches them
with policy data from a legacy policy administration system (SOAP). It validates, de-duplicates and
routes every claim and publishes the result as an event to Kafka.

> Status: in development. Both channels (REST and broker CSV) run through validation, duplicate check,
> PolicyCore enrichment (SOAP, with timeout, retries and circuit breaker) and routing, and are published to
> Kafka (`claims.accepted`, `claims.review`, `claims.rejected`), with an audit trail, a summary per broker
> file, Prometheus metrics and the correlation ID in the log lines of each claim.

## Overview

![System context](docs/c4/images/structurizr-SystemContext.svg)

## Documentation

- [Architecture documentation (arc42)](docs/arc42/README.md)
- [Architecture decisions](docs/adr/README.md)
- [C4 model (Structurizr DSL)](docs/c4/README.md)

## Build and run

Requires Docker and any JDK to start Gradle; the Gradle toolchain downloads JDK 21 if it is missing.
The tests start their own PostgreSQL, Kafka and PolicyCore mock in containers (Testcontainers); `bootRun` uses the
ones from Docker Compose.

```bash
docker compose up -d --wait   # PostgreSQL :5433, Kafka :9092, Kafka UI :8081, PolicyCore mock :8089
./gradlew build      # compile and run all tests
./gradlew bootRun    # start the service on http://localhost:8080
curl localhost:8080/actuator/health
curl -i localhost:8080/claims -H 'Content-Type: application/json' \
  -d '{"claimNumber":"P-1","policyNo":"POL-12345678","dateOfLoss":"2026-12-20","category":"water","amount":{"value":1250,"currency":"EUR"}}'
cp my-broker-file.csv data/inbox/   # broker CSV, format in docs/arc42/03-context-and-scope.md
curl localhost:8080/actuator/prometheus | grep claimbridge_   # metrics
./gradlew bootRun --args='--spring.profiles.active=json-logs'  # JSON log lines (ECS)
```

Events: Kafka UI on http://localhost:8081. Results in the database (`localhost:5433`, user and password
`claimbridge`): `claim_audit` (every published claim), `batch_summary` (one row per broker file),
`dead_letter` (broker rows that could not be published).

Continuous integration: [GitHub Actions](.github/workflows/ci.yml) runs `./gradlew build` on every push
to `main` and on every pull request.

## Stack

Java 21 · Spring Boot 4.1 · Apache Camel 4.22 · PostgreSQL · Apache Kafka · Docker Compose
