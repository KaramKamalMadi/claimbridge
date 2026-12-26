# 0005. Technology stack and versions

- Status: accepted
- Date: 2026-12-25

## Context

claimbridge needs a JVM runtime, an application framework that Camel integrates with, a build tool and
a relational database. Nothing outside the project prescribes these. Camel releases its Spring Boot
starters against specific Spring Boot versions, so the two cannot be chosen independently.

## Decision

| Area | Choice |
|------|--------|
| Language and runtime | Java 21 (LTS) |
| Framework | Spring Boot 4.1.x |
| Integration | Apache Camel 4.22.x, versions managed by `camel-spring-boot-bom` |
| Build | Gradle with Kotlin DSL |
| Database | PostgreSQL 17 |

Spring Boot 4.1 is the newest line that Camel 4.22 officially supports (4.0–4.1).

## Alternatives considered

| Option | Why not |
|--------|---------|
| Spring Boot 4.2 | Not supported by Camel 4.22; combinations outside the supported range are untested. |
| Spring Boot 3.x with an older Camel 4 LTS | Older generation, no longer offered by start.spring.io; a new project should start on the current line. |
| Camel on Quarkus | See ADR 0001. |
| Maven | Equally suitable; Gradle chosen for the concise Kotlin build script. |
| MySQL / MariaDB | Equally suitable; PostgreSQL has the better JSON support and is the common default for new services. |

## Consequences

- Spring Boot is upgraded only together with a Camel release that supports the new version; check the
  Camel release notes before every upgrade (risk 2 in arc42 section 11).
- Java 21 features (records, pattern matching, virtual threads) are available.
- The Gradle toolchain pins Java 21 and downloads it (foojay resolver) on machines with a different JDK,
  so the build never compiles with the wrong version by accident.
