# 6. Runtime view

## 6.1 Partner reports a claim (happy path)

```mermaid
sequenceDiagram
    autonumber
    participant P as Partner system
    participant R as REST intake
    participant V as Validation
    participant D as Duplicate check
    participant E as Policy enrichment
    participant PC as PolicyCore
    participant CR as Claim router
    participant PU as Event publisher
    participant K as Kafka
    P->>R: POST /claims (JSON)
    R->>V: Claim (canonical)
    V->>D: valid claim
    D->>D: store key (source, external reference)
    D->>E: new claim
    E->>PC: GetPolicy(policyNumber)
    PC-->>E: policy active, coverage period
    E->>CR: enriched claim
    CR->>PU: claim, decision accepted (amount <= 2,000 EUR)
    PU->>K: claims.accepted, key = claim ID
    K-->>PU: acknowledged
    PU-->>D: published
    D->>D: confirm key
    R-->>P: 202 Accepted, claimId
```

The partner gets `202 Accepted` with the claim ID once the event is on Kafka; consumers get the outcome as an
event. After the send, a Wire Tap writes the claim to the audit table on its own thread.

## 6.2 Broker file with a bad row

```mermaid
sequenceDiagram
    autonumber
    participant I as Broker inbox
    participant B as Batch intake
    participant V as Validation
    participant P as Event publisher
    participant K as Kafka
    participant DB as Database
    B->>I: poll, read claims-2026-12-24.csv
    B->>B: split into rows
    loop every row
        B->>V: Claim
        alt valid
            V->>P: continues as in 6.1, router sends claim with outcome
        else invalid (e.g. amount missing, row 2)
            V->>P: claim as rejected (reason MISSING_AMOUNT)
        end
        P->>K: claims.accepted / claims.review / claims.rejected
        P-->>B: row finished with its final outcome
        B->>B: count the outcome
    end
    B->>DB: write batch summary (read, accepted, review, rejected, duplicate, dead-lettered)
    B->>I: move file to .done
```

The batch summary only counts a row after its final outcome is known ([ADR 0012](../adr/0012-batch-summary-from-the-splitter.md)).
Example of `batch_summary` for a file with 3 rows, one without amount:

| file_name | status | rows_read | accepted | review | rejected | duplicate | dead_lettered |
|-----------|--------|-----------|----------|--------|----------|-----------|---------------|
| claims-2026-12-24.csv | DONE | 3 | 2 | 0 | 1 | 0 | 0 |

If the file cannot be read or a row fails with a technical error, the file moves to `.error` and gets a
summary with status `FAILED`, zero counts and the error; rows published before the failure are in
`claim_audit`. A bad row never stops the
other rows. Two kinds of bad input are handled differently:

- A row with a wrong **value** (missing amount, unknown policy number format) is a business error: that row
  is rejected with its reasons, the other rows continue.
- A file with a wrong **structure** (required columns missing, broken CSV syntax such as an unclosed quote)
  cannot be read reliably: the whole file moves to `.error` and no row is published, so the broker can fix
  and resend it as a whole.

## 6.3 PolicyCore is down

```mermaid
sequenceDiagram
    autonumber
    participant E as Policy enrichment
    participant CB as Circuit breaker
    participant PCALL as policy-call
    participant PC as PolicyCore
    participant CR as Claim router
    participant PU as Event publisher
    E->>CB: GetPolicy
    CB->>PCALL: one breaker call
    PCALL->>PC: call (timeout 3 s)
    PC--xPCALL: timeout
    PCALL->>PC: retry 2x with backoff (500 ms, 1 s)
    PC--xPCALL: timeout
    PCALL--xCB: failed after retries
    CB-->>E: fallback: policy unavailable
    E->>CR: claim with POLICY_CHECK_PENDING
    CR->>PU: claim, decision review
    PU->>PU: send to claims.review
    Note over CB: after repeated failures the breaker opens:<br/>calls fail fast for 30 s, claims go straight to review<br/>then one trial call decides whether it closes again
```

A `PolicyNotFound` fault is an answer, not a failure: the claim is rejected (`UNKNOWN_POLICY`) and the
breaker counts the call as a success, not a failure. A claim sent to review because of PolicyCore keeps its other review reasons
(e.g. `[POLICY_CHECK_PENDING, AMOUNT_ABOVE_LIMIT]`). A broker file is no longer stopped by an outage: its
rows go to review and the file moves to `.done`.

## 6.4 Same claim delivered twice

The duplicate check finds the key `source:externalReference` in `received_claim` and stops the claim; the same reference from the other channel is a different key. For a batch row the batch summary counts it as `duplicate`.
The REST caller gets `200 OK` with the claim ID of the first delivery; no second event is published.

A claim that was **rejected** after the duplicate check (unknown policy, loss outside the coverage) has
released its key: the sender can send a corrected version under the same reference and gets `202`.

Two special cases ([ADR 0009](../adr/0009-own-idempotent-repository-with-first-claim-id.md)):

- **The first delivery is still running** (its key is not confirmed yet): REST answers `409` with
  `Retry-After`; a broker row is retried with a delay until the first delivery finished or its lease expired.
- **The first delivery died** (crash between storing the key and publishing): after the lease of
  2 minutes the next delivery takes the key over and processes the claim with the original claim ID.
