# 2. Constraints

## 2.1 Technical constraints

| Constraint | Background |
|------------|------------|
| Java 21 (LTS) | Current LTS supported by Spring Boot 4 and Camel 4. |
| Spring Boot 4.1.x | Camel Spring Boot 4.22 supports Spring Boot 4.0–4.1. |
| Apache Camel 4.22.x via the `camel-spring-boot-bom` | One managed version for all Camel starters. |
| Gradle with Kotlin DSL | Build tool of choice. |
| PostgreSQL 17, schema managed by Flyway | One relational store for claims, keys, audit and summaries. |
| Apache Kafka (KRaft mode, no ZooKeeper) | The insurer's event backbone. |
| PolicyCore offers SOAP 1.1 only, contract given as WSDL | Legacy system; cannot be changed. |
| Runs completely with Docker Compose | No cloud account needed to try it. |
| Only open-source dependencies | Public repository. |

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
