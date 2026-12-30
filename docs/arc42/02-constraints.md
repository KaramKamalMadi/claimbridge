# 2. Constraints

Only requirements imposed from outside are listed here. Technology choices made by the project are
architecture decisions ([ADR 0005](../adr/0005-technology-stack-and-versions.md)).

## 2.1 Technical constraints

| Constraint | Background |
|------------|------------|
| PolicyCore offers policy lookup only as SOAP 1.1, contract given as WSDL | Legacy core system; its interface cannot be changed. |
| Brokers deliver claims as CSV files in a fixed layout (UTF-8, `;` separator, header row) | Format set by the brokers' systems; claimbridge must accept it as is. |
| Outcomes are published to Apache Kafka | Kafka is the insurer's existing event backbone; downstream systems already consume from it. |
| Only open-source dependencies | Public repository, no licence costs. |
| Infrastructure runs with Docker Compose, the service with Gradle (container image planned) | Anyone can try it without a cloud account. |

## 2.2 Organisational constraints

| Constraint | Background |
|------------|------------|
| Public GitHub repository | Fictional data only, no secrets in the repository. |
| Built in small milestones, each green in CI | History should be readable commit by commit. |
| Documentation as code | arc42 in Markdown, C4 in Structurizr DSL, ADRs in Markdown, all reviewed with the code. |

## 2.3 Conventions

- English for code, documentation and commit messages (Conventional Commits).
- Architecture decisions as ADRs in [`docs/adr`](../adr/README.md) (Michael Nygard format).
- Diagrams are generated from [`docs/c4/workspace.dsl`](../c4/workspace.dsl), not drawn by hand.
