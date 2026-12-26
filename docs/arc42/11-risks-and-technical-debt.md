# 11. Risks and technical debt

| # | Risk / debt | Impact | Mitigation |
|---|-------------|--------|------------|
| 1 | Event published but database write fails (or the other way round): no shared transaction between Kafka and PostgreSQL | Duplicate or missing event | Accepted for now; consumers are idempotent by claim ID. Transactional outbox as a later improvement. |
| 2 | Camel 4.22 is only certified for Spring Boot 4.0–4.1 | Upgrade blocked until a newer Camel release | Pin Boot 4.1.x; check the Camel release notes before upgrading ([ADR 0005](../adr/0005-technology-stack-and-versions.md)). |
| 3 | PolicyCore contract is simulated | Real legacy systems behave differently (encodings, faults, slow responses) | WireMock scenarios for timeouts, faults and malformed XML. |
| 4 | Fixed review thresholds | Business wants to change them often | Configuration properties; rules engine out of scope. |
| 5 | Two Jackson generations: Camel uses Jackson 2, Spring Boot 4 uses Jackson 3 | JSON settings must be made twice; dates could serialise differently | Camel Jackson configured explicitly (`camel.dataformat.jackson`), route tests check the JSON; remove when Camel moves to Jackson 3 ([ADR 0007](../adr/0007-rest-intake-with-camel-rest-dsl.md)). |
