# 9. Architecture decisions

Decisions are recorded as ADRs in [`docs/adr`](../adr/README.md).

| ADR | Decision | Status |
|-----|----------|--------|
| [0001](../adr/0001-apache-camel-on-spring-boot.md) | Apache Camel on Spring Boot as the integration layer | accepted |
| [0002](../adr/0002-canonical-claim-model.md) | One canonical claim model for all channels | accepted |
| [0003](../adr/0003-idempotent-repository-in-postgresql.md) | Duplicate-check keys in PostgreSQL | superseded by 0009 |
| [0004](../adr/0004-soap-client-with-camel-cxf.md) | WSDL-first SOAP client with Camel CXF | accepted |
| [0005](../adr/0005-technology-stack-and-versions.md) | Java 21, Spring Boot 4.1, Camel 4.22, Gradle, PostgreSQL | accepted |
| [0006](../adr/0006-flyway-for-schema-migrations.md) | Flyway for schema migrations, forward-only | accepted |
| [0007](../adr/0007-rest-intake-with-camel-rest-dsl.md) | REST intake with the Camel REST DSL on platform-http | accepted |
| [0008](../adr/0008-business-validation-with-reason-codes.md) | Business validation in plain Java with reason codes | accepted |
| [0009](../adr/0009-own-idempotent-repository-with-first-claim-id.md) | Own idempotent repository that keeps the first claim ID | accepted |
| [0010](../adr/0010-policycore-resilience-with-camel-circuit-breaker.md) | Timeout, retry and circuit breaker around PolicyCore; review as fallback | accepted |
| [0011](../adr/0011-claim-events-on-kafka-with-camel-kafka.md) | One Kafka topic per decision, canonical claim as JSON, key = claim ID | accepted |
| [0012](../adr/0012-batch-summary-from-the-splitter.md) | Batch summary from the Splitter's aggregation strategy instead of a separate Aggregator | accepted |
