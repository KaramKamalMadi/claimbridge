# 0006. Flyway for schema migrations

- Status: accepted
- Date: 2026-12-25

## Context

The database schema changes with the code and must be identical on every developer machine, in CI and
in every deployment. Changes must be reviewable in merge requests.

## Decision

Manage the schema with Flyway: versioned plain SQL files in `src/main/resources/db/migration`
(`V<n>__<description>.sql`), applied automatically by Spring Boot at startup. Migrations are
forward-only; a mistake is fixed by a new migration. Hibernate, if used, runs with `ddl-auto=validate`.

## Alternatives considered

| Option | Why not |
|--------|---------|
| Liquibase | Strengths (one changelog for several database vendors, free rollback blocks, preconditions, diff) bring little with a single PostgreSQL database; XML/YAML changelogs are harder to review than SQL. Would be the choice for multi-vendor products. |
| Hibernate `ddl-auto=update` | Not reviewable, no history, no data migrations; unsafe outside experiments. |
| Manual SQL scripts | No record of which script ran where. |

## Consequences

- Reviewers read the exact SQL that runs in production.
- An applied migration must never be edited; Flyway detects changes by checksum and refuses to start.
- No automatic rollback; deployments must be planned forward-only.
