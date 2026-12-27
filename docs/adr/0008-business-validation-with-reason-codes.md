# 0008. Business validation in plain Java with reason codes

- Status: accepted
- Date: 2026-12-27

## Context

Every claim, from either channel, is checked against the same business rules (arc42 8.1). A failed check
is not an exception: the claim is published to `claims.rejected` and, for REST, the caller gets `400`.
Senders and downstream systems need stable, machine-readable reasons, and the sender should see every
problem at once.

## Decision

`ClaimValidator` is a plain Java class that checks the canonical `Claim` and returns all failures as
values of the `Reason` enum. The validation route stores them in the claim's `Outcome` (`REJECTED`).
It runs inside the Camel pipeline after the channel mapping, for both channels.

## Alternatives considered

| Option | Why not |
|--------|---------|
| Jakarta Bean Validation (`@NotNull`, `@Pattern` on the DTOs) | Annotations sit on each channel's DTO, so the rules would be repeated per channel; rules that need the clock (loss date not in the future) need custom validators; messages are free text instead of stable codes. |
| Camel `validate()` / predicate validator | Stops at the first failing predicate and throws an exception; we want all reasons and no exception for a business result. |
| Schema validation (JSON Schema, CSV schema) | Checks format per channel, not the business rules on the canonical model. Format errors are already answered by the JSON binding. |

## Consequences

- One rule set for all channels, unit-tested without Spring or Camel.
- `Reason` is part of the event contract: codes can be added, existing ones must not be renamed.
- New rules need code, not configuration; thresholds that change often belong to routing properties.
