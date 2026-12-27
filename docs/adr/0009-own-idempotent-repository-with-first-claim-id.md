# 0009. Own idempotent repository that keeps the first claim ID

- Status: accepted
- Date: 2026-12-27
- Supersedes: [ADR 0003](0003-idempotent-repository-in-postgresql.md)

## Context

ADR 0003 chose Camel's Idempotent Consumer with `JdbcMessageIdRepository`. That repository stores only
the key. The runtime view (arc42 6.4) requires more: a partner who sends the same claim again gets
`200 OK` with the claim ID of the first delivery. The key store must therefore know which claim a key
belongs to.

## Decision

Keep the Idempotent Consumer EIP, the key `source:externalReference`, PostgreSQL and the 90-day
retention from ADR 0003, but back the EIP with our own repository `ClaimKeyRepository` on the table
`claim_key (key, claim_id, received_at)`, created by Flyway.

- The key is stored with `insert … on conflict (key) do nothing`, so of two instances that see the same
  claim at the same moment exactly one wins.
- The repository implements the exchange-based `add(exchange, key)` to take the claim ID from the message.
- `removeOnFailure` removes the key again when a later step fails, so a retry is processed.
- Only valid claims reach the check; a rejected claim stores no key and can be sent again once fixed.

## Alternatives considered

| Option | Why not |
|--------|---------|
| `JdbcMessageIdRepository` plus a second table for the claim ID | Two writes for one fact; the tables can disagree. |
| Look the first claim up in the audit table | The audit is written later in the flow and asynchronously (Wire Tap); a fast resend could miss it. |
| Unique constraint on a claims table, no EIP | Duplicates are found only at the end of the flow, after the PolicyCore call. |

## Consequences

- One small class of our own instead of a Camel-provided repository; covered by an integration test
  against PostgreSQL.
- `claim_key` is both the duplicate check and the lookup "which claim ID did this delivery get".
- Keys older than the retention are deleted by a scheduled route, so the table does not grow forever.
