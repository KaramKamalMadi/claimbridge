# 3. Context and scope

## 3.1 Business context

![System context](../c4/images/structurizr-SystemContext.svg)

| Neighbour | Input to claimbridge | Output from claimbridge |
|-----------|----------------------|-------------------------|
| Partner system | One claim per request (JSON) | Receipt with claim ID, or validation errors (HTTP 400) |
| Insurance broker | CSV file with many claims | Per-file summary (rows read, accepted, review, rejected) |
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
| Partner → claimbridge | HTTPS, REST, JSON, OpenAPI 3 | `POST /claims`, optional `X-Correlation-Id` header |
| Broker → claimbridge | CSV (UTF-8, `;` separator, header row) in an inbox folder | Processed files move to `.done`, broken files to `.error` |
| claimbridge → PolicyCore | SOAP 1.1 over HTTPS, WSDL-first | Operation `GetPolicy`; fault `PolicyNotFound` |
| claimbridge → Kafka | Kafka protocol, JSON values, key = claim ID | At-least-once delivery, consumers must be idempotent |
| Consumers → Kafka | Kafka protocol | Downstream systems poll their topics; claimbridge does not call them |
| claimbridge → PostgreSQL | JDBC | Claims, duplicate-check keys, audit, summaries |
| Monitoring → claimbridge | HTTP pull (scrape), Spring Boot Actuator, Prometheus format | Prometheus calls `/actuator/prometheus`; `/actuator/health` for liveness and readiness |
