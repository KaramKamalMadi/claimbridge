# Architecture decision records

Format: [Michael Nygard](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions).
New ADR: copy [`template.md`](template.md), take the next number, status `proposed` until reviewed.

| ADR | Title | Status |
|-----|-------|--------|
| [0001](0001-apache-camel-on-spring-boot.md) | Apache Camel on Spring Boot as the integration layer | accepted |
| [0002](0002-canonical-claim-model.md) | One canonical claim model for all channels | accepted |
| [0003](0003-idempotent-repository-in-postgresql.md) | Duplicate-check keys in PostgreSQL | superseded by 0009 |
| [0004](0004-soap-client-with-camel-cxf.md) | WSDL-first SOAP client with Camel CXF | accepted |
| [0005](0005-technology-stack-and-versions.md) | Technology stack and versions | accepted |
| [0006](0006-flyway-for-schema-migrations.md) | Flyway for schema migrations | accepted |
| [0007](0007-rest-intake-with-camel-rest-dsl.md) | REST intake with the Camel REST DSL on platform-http | accepted |
| [0008](0008-business-validation-with-reason-codes.md) | Business validation in plain Java with reason codes | accepted |
| [0009](0009-own-idempotent-repository-with-first-claim-id.md) | Own idempotent repository that keeps the first claim ID | accepted |
| [0010](0010-policycore-resilience-with-camel-circuit-breaker.md) | PolicyCore resilience with the Camel Circuit Breaker EIP and Resilience4j | accepted |
| [0011](0011-claim-events-on-kafka-with-camel-kafka.md) | Claim events on Kafka with Camel Kafka | accepted |
| [0012](0012-batch-summary-from-the-splitter.md) | Batch summary from the Splitter's aggregation strategy | accepted |
