# 0001. Apache Camel on Spring Boot as the integration layer

- Status: accepted
- Date: 2026-12-25

## Context

claimbridge connects REST, files, SOAP, a database and Kafka, and needs splitting, routing,
de-duplication, enrichment, retries and dead-lettering. Writing this by hand means re-implementing
well-known integration patterns and their error handling.

## Decision

Use Apache Camel 4.22 with `camel-spring-boot` on Spring Boot 4.1. Routes are Java DSL `RouteBuilder`
beans; business logic (mapping, validation, rules) stays in plain Spring beans that routes call.

## Alternatives considered

| Option | Why not |
|--------|---------|
| Plain Spring Boot (Spring Web, Spring Kafka, scheduled file polling) | Splitter, idempotency, enrichment and dead-lettering written by hand; flow spread over many classes. |
| Spring Integration | Same patterns, but fewer ready components (CXF, CSV) and less readable flows for this case. |
| iPaaS (MuleSoft, Boomi, Workato) | License cost, vendor lock-in, not runnable from a public repository. |
| Camel on Quarkus | Valid; Spring Boot chosen for its wider use in the target projects. |

## Consequences

- The whole flow is visible as routes named after its steps and built from EIPs; tests can add mocks to routes.
- Camel releases decide which Spring Boot versions are usable (see risk 2 in arc42 section 11).
- The team must know Camel's exchange model and error handling.
