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
retention from ADR 0003, but back the EIP with our own repository `ReceivedClaimRepository` on the table
`received_claim (delivery_key, claim_id, received_at, confirmed)`, created by Flyway. One row means
"a claim with this delivery key has been received, under this claim ID, and is finished or still in progress".

- A key is stored **unconfirmed** with `insert … on conflict (delivery_key) do …`, so of two deliveries that see the
  same claim at the same moment exactly one wins. The winner is the key's **owner** (exchange property
  with its claim ID).
- The key is **confirmed** when the claim has passed the publisher (`completionEager`); only then is it a
  real duplicate. If a later step fails, the owner removes its unconfirmed key so a retry is processed.
- Only the owner can confirm or remove a key. Camel also runs the completion for duplicates; without this
  rule a failing duplicate would delete the original's key.
- A delivery that meets an **unconfirmed** key is not a duplicate yet: REST answers `409` with
  `Retry-After`, a broker row is retried with a delay.
- An unconfirmed key older than the **lease** (2 minutes) belongs to a delivery that died, for example in
  a crash. The next delivery takes it over and continues with the **original claim ID**, so a repeated
  event carries the same ID and consumers can drop it.
- Only valid claims reach the check; a claim rejected by validation stores no key. A claim rejected
  later (unknown policy, loss outside the coverage) **releases** its key, so the sender can send a corrected
  version under the same reference. Only accepted and review claims keep their key.

## Alternatives considered

| Option | Why not |
|--------|---------|
| `JdbcMessageIdRepository` plus a second table for the claim ID | Two writes for one fact; the tables can disagree. |
| Look the first claim up in the audit table | The audit is written later in the flow and asynchronously (Wire Tap); a fast resend could miss it. |
| Unique constraint on a claims table, no EIP | Duplicates are found only at the end of the flow, after the PolicyCore call. |

## Consequences

- One small class of our own instead of a Camel-provided repository; covered by an integration test
  against PostgreSQL.
- Delivery to Kafka is at-least-once: after a crash between publishing and confirming, the claim is
  published again with the same claim ID.
- `received_claim` is both the duplicate check and the lookup "which claim ID did this delivery get".
- Keys older than the retention are deleted by a scheduled route, so the table does not grow forever.
