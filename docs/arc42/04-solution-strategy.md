# 4. Solution strategy

| Quality goal / requirement | Approach | Details |
|----------------------------|----------|---------|
| Channels differ, rules must not | **Canonical claim model**: each intake route translates its format into one `Claim`; everything after that sees only `Claim`. | [ADR 0002](../adr/0002-canonical-claim-model.md) |
| Integration logic readable and testable | **Apache Camel on Spring Boot**; each step of the flow is a named route using Enterprise Integration Patterns. | [ADR 0001](../adr/0001-apache-camel-on-spring-boot.md) |
| Reliability: process once | **Idempotent Consumer** with keys stored in PostgreSQL (`source` + `external reference`). | [ADR 0009](../adr/0009-own-idempotent-repository-with-first-claim-id.md) |
| Reliability: nothing lost | Errors never drop a message silently: invalid → `claims.rejected`; PolicyCore errors → retry, then review; a broker row that cannot be published → **Dead Letter Channel** (`dead_letter`); REST callers get `409`/`503` and resend; broken files → `.error` folder. | [8.2](08-crosscutting-concepts.md#82-error-handling) |
| Resilience against PolicyCore | **Retry with backoff + circuit breaker** (Resilience4j); when open, claims go to review instead of waiting. | [10.2](10-quality-requirements.md) |
| Legacy SOAP integration | **WSDL-first client with Camel CXF**; generated classes, contract in the repository. | [ADR 0004](../adr/0004-soap-client-with-camel-cxf.md) |
| Loose coupling to consumers | **Events on Kafka**, one topic per outcome. claimbridge does not know who consumes them. | [5](05-building-block-view.md) |
| Traceability | **Correlation ID** per claim in logs, events and audit; **Wire Tap** to the audit table. | [8.3](08-crosscutting-concepts.md#83-traceability) |
| Testability | Route tests run the pipeline inside the application, with a `MockEndpoint` woven in by `AdviceWith`, against Testcontainers (PostgreSQL, Kafka, WireMock for PolicyCore); rules are plain unit tests. | [8.5](08-crosscutting-concepts.md#85-testing) |
| Reviewable, repeatable schema | **Flyway** migrations in plain SQL, applied at startup. | [ADR 0006](../adr/0006-flyway-for-schema-migrations.md) |
