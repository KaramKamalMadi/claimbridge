# 3. Context and scope

## 3.1 Business context

![System context](../c4/images/structurizr-SystemContext.svg)

| Neighbour | Input to claimbridge | Output from claimbridge |
|-----------|----------------------|-------------------------|
| Partner system | One claim per request (JSON) | Receipt with claim ID (`202`, `200` for a resend), or the rejection reasons (`400`); `409` or `503` with `Retry-After` when the claim cannot be finished yet |
| Insurance broker | CSV file with many claims | Per-file summary (rows read, accepted, review, rejected, duplicate, dead-lettered), stored in `batch_summary`; sending it to the broker is out of scope |
| PolicyCore | Policy data: holder, status, coverage period, product | Policy lookup by policy number |
| Kafka → Claims handling system | – | `claims.accepted` |
| Kafka → Review workbench | – | `claims.review` with the reason for review |
| Kafka → (partner notification, analytics) | – | `claims.rejected` with the rejection reason |
| Monitoring | – | Health status and metrics |

**Out of scope:** settling claims, the review UI, notifying partners, broker file transfer (SFTP server),
authentication of partners (handled by an API gateway in front of claimbridge).

## 3.2 Technical context

| Channel | Protocol / format | Notes |
|---------|-------------------|-------|
| Partner → claimbridge | HTTP (HTTPS in production, terminated in front of the service), REST, JSON, OpenAPI 3 | `POST /claims`, optional `X-Correlation-Id` header; OpenAPI document at `/api-doc`; example below |
| Broker → claimbridge | CSV (UTF-8, `;` separator, header row) in an inbox folder | Processed files move to `.done`, broken files to `.error` |
| claimbridge → PolicyCore | SOAP 1.1 over HTTP (HTTPS in production), WSDL-first ([`policycore.wsdl`](../../src/main/resources/wsdl/policycore.wsdl)) | Operation `GetPolicy(policyNumber)` returns holder, product, status and coverage period; fault `PolicyNotFound`. Simulated by WireMock ([`wiremock/policycore`](../../wiremock/policycore/README.md)) |
| claimbridge → Kafka | Kafka protocol, JSON values, key = claim ID | At-least-once delivery, consumers must be idempotent |
| Consumers → Kafka | Kafka protocol | Downstream systems poll their topics; claimbridge does not call them |
| claimbridge → PostgreSQL | JDBC | Received claims (duplicate check), audit, batch summaries, dead letters |
| Monitoring → claimbridge | HTTP pull (scrape), Spring Boot Actuator, Prometheus format | Prometheus calls `/actuator/prometheus`; `/actuator/health` for liveness and readiness |

### Partner API example

```http
POST /claims
Content-Type: application/json
X-Correlation-Id: demo-1

{"claimNumber": "P-2026-0001", "policyNo": "POL-12345678", "dateOfLoss": "2026-12-01",
 "category": "water", "amount": {"value": 1250.00, "currency": "EUR"},
 "description": "Burst pipe in the kitchen"}
```

```http
HTTP/1.1 202 Accepted
X-Correlation-Id: demo-1

{"claimId": "ca90a7cb-1b10-4ec6-b359-0ede589aafef", "correlationId": "demo-1"}
```

A missing body, malformed JSON or a field of the wrong type is answered with `400`; unknown fields are ignored.
A claim that breaks a business rule is answered with `400` and all reason codes (and still published as rejected):

```http
HTTP/1.1 400 Bad Request

{"error": "Claim is invalid", "claimId": "5b0e…", "reasons": ["INVALID_POLICY_NUMBER", "MISSING_LOSS_TYPE"]}
```

Claims that go to review get `202` like accepted ones; the decision arrives as an event.
A claim sent again gets `200` with the claim ID of the first delivery. If the first delivery is still
being processed, the answer is `409` with `Retry-After: 5`.

### Broker CSV example

```csv
broker_ref;policy_no;loss_date;loss_type;amount_eur;description
B-0815-17;POL-12345678;01.12.2026;Leitungswasser;1.250,50;Rohrbruch in der Küche
B-0815-18;POL-87654321;03.12.2026;Sturm;3.900,00;Dach abgedeckt
```

The header row is required and must contain these columns; order does not matter and extra columns are
ignored. Files are read as UTF-8, with or without byte order mark (Excel "CSV UTF-8"); the extension
`.csv` is matched case-insensitively. The field mapping is in [8.1](08-crosscutting-concepts.md#channel-mappings-message-translator).