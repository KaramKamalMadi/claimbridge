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
    participant K as Kafka
    P->>R: POST /claims (JSON)
    R->>V: Claim (canonical)
    V->>D: valid claim
    D->>D: store key (source, external reference)
    D->>E: new claim
    E->>PC: GetPolicy(policyNumber)
    PC-->>E: policy active, coverage period
    E->>CR: enriched claim
    CR->>K: claims.accepted (amount <= 2,000 EUR)
    R-->>P: 202 Accepted, claimId
```

The partner gets `202 Accepted` with the claim ID; the outcome arrives as an event.

## 6.2 Broker file with a bad row

```mermaid
sequenceDiagram
    autonumber
    participant I as Broker inbox
    participant B as Batch intake
    participant V as Validation
    participant K as Kafka
    participant S as Batch summary
    B->>I: poll, read claims-2026-12-24.csv
    B->>B: split into rows
    loop every row
        B->>V: Claim
        alt valid
            V->>V: continue as in 6.1
        else invalid (e.g. amount missing)
            V->>K: claims.rejected (reason MISSING_AMOUNT, row 7)
        end
        B->>S: row outcome
    end
    S->>S: all rows counted → store summary
    B->>I: move file to .done
```

A bad row never stops the other rows. A file that cannot be parsed at all moves to `.error`.

## 6.3 PolicyCore is down

```mermaid
sequenceDiagram
    autonumber
    participant E as Policy enrichment
    participant CB as Circuit breaker
    participant PC as PolicyCore
    participant CR as Claim router
    participant K as Kafka
    E->>CB: GetPolicy
    CB->>PC: call (timeout 3 s)
    PC--xCB: timeout
    CB->>PC: retry 2x with backoff
    PC--xCB: timeout
    CB-->>E: fallback: policy unknown
    E->>CR: claim with POLICY_CHECK_PENDING
    CR->>K: claims.review
    Note over CB: after repeated failures the breaker opens:<br/>calls fail fast for 30 s, claims go straight to review
```

## 6.4 Same claim delivered twice

The duplicate check finds the key `(source, external reference)` and stops the exchange.
The REST caller gets `200 OK` with the claim ID of the first delivery; no second event is published.
