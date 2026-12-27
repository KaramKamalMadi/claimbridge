# 0003. Duplicate-check keys in PostgreSQL

- Status: superseded by [ADR 0009](0009-own-idempotent-repository-with-first-claim-id.md)
- Date: 2026-12-25

## Context

Partners retry on timeouts and brokers sometimes resend files. A claim must be processed only once
(quality goal 1), also across restarts and with more than one instance.

## Decision

Use Camel's Idempotent Consumer with `JdbcMessageIdRepository` on the existing PostgreSQL database.
Key: `source + ":" + externalReference`. Keys are kept for 90 days.

## Alternatives considered

| Option | Why not |
|--------|---------|
| In-memory repository | Lost on restart; not shared between instances. |
| Redis / Infinispan | One more system to run for one table's worth of data. |
| Kafka-based repository | Works, but harder to inspect and clean up than a table. |
| Unique constraint only | Detects duplicates late, after enrichment calls were already made. |

## Consequences

- Duplicates survive restarts and are shared between instances.
- Key and claim are written in separate steps; see risk 1 in arc42 section 11.
