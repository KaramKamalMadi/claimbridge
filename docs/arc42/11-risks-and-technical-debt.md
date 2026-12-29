# 11. Risks and technical debt

| # | Risk / debt | Impact | Mitigation |
|---|-------------|--------|------------|
| 1 | Event published but database write fails (or the other way round): no shared transaction between Kafka and PostgreSQL | Duplicate or missing event | Accepted for now. If publishing fails, the duplicate-check key is removed so the claim can be retried; after a crash an unconfirmed key is taken over after its lease and the claim is published again with the same claim ID, so consumers must be idempotent by claim ID (at-least-once). Transactional outbox as a later improvement. |
| 2 | Camel 4.22 is only certified for Spring Boot 4.0–4.1 | Upgrade blocked until a newer Camel release | Pin Boot 4.1.x; check the Camel release notes before upgrading ([ADR 0005](../adr/0005-technology-stack-and-versions.md)). |
| 3 | PolicyCore contract is simulated | Real legacy systems behave differently (encodings, faults, slow responses) | WireMock mappings shared by tests and Compose: `PolicyNotFound` fault, a cancelled policy, HTTP 503, a fault without detail, a slow answer, a failure that recovers, a policy without status (see `wiremock/policycore/README.md`). |
| 4 | Fixed review thresholds | Business wants to change them often | Configuration properties; rules engine out of scope. |
| 5 | Two Jackson generations: Camel uses Jackson 2, Spring Boot 4 uses Jackson 3 | JSON settings must be made twice; dates could serialise differently | Camel Jackson configured explicitly (`camel.dataformat.jackson`), route tests check the JSON; remove when Camel moves to Jackson 3 ([ADR 0007](../adr/0007-rest-intake-with-camel-rest-dsl.md)). |
| 6 | A broker file is read into memory as a whole before splitting | Very large files need much heap | Fine for daily files (P1: 10,000 rows); switch to streaming CSV parsing if files grow. |
| 7 | A technical error in one row moves the whole file to `.error` after the other rows were already published | Re-delivering the file would publish those rows again | The duplicate check removes repeats once it exists; technical errors get retries and a Dead Letter Channel with Kafka. |
