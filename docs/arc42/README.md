# claimbridge – Architecture documentation (arc42)

Template: [arc42](https://arc42.org), version 8.2. Diagrams follow the [C4 model](https://c4model.com)
and are generated from one model in [`../c4/workspace.dsl`](../c4/workspace.dsl).

| # | Section | Status |
|---|---------|--------|
| 1 | [Introduction and goals](01-introduction-and-goals.md) | drafted |
| 2 | [Constraints](02-constraints.md) | drafted |
| 3 | [Context and scope](03-context-and-scope.md) | drafted |
| 4 | [Solution strategy](04-solution-strategy.md) | drafted |
| 5 | [Building block view](05-building-block-view.md) | level 1 and 2 drafted |
| 6 | [Runtime view](06-runtime-view.md) | main scenarios drafted |
| 7 | [Deployment view](07-deployment-view.md) | infrastructure in Docker Compose (PostgreSQL, Kafka, Kafka UI, PolicyCore mock); the service runs with `bootRun` |
| 8 | [Crosscutting concepts](08-crosscutting-concepts.md) | drafted |
| 9 | [Architecture decisions](09-architecture-decisions.md) | ADR 0001–0012 |
| 10 | [Quality requirements](10-quality-requirements.md) | drafted |
| 11 | [Risks and technical debt](11-risks-and-technical-debt.md) | first list |
| 12 | [Glossary](12-glossary.md) | drafted |

Sections 5–8 and 11 grow with the implementation. Each milestone updates them in the same commit as the code.
