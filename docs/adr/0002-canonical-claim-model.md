# 0002. One canonical claim model for all channels

- Status: accepted
- Date: 2026-12-25

## Context

Partners send JSON, brokers send CSV with other field names and formats, more channels will follow.
Validation, enrichment and routing must behave the same for every channel.

## Decision

Each intake route translates its input into one `Claim` record (arc42 8.1) immediately after reading it.
Everything after intake works only with `Claim`. Events on Kafka also carry the canonical model.

## Alternatives considered

| Option | Why not |
|--------|---------|
| Process each format separately | Rules duplicated per channel; behaviour drifts. |
| Pass the raw payload and map at the end | Every step needs to know every format. |

## Consequences

- A new channel needs only a route and a mapper (quality scenario C1).
- The canonical model becomes a contract for Kafka consumers; changes must stay backward compatible.
