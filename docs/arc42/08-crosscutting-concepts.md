# 8. Crosscutting concepts

## 8.1 Canonical claim model

| Field | Type | Notes |
|-------|------|-------|
| `claimId` | UUID | Assigned by claimbridge at intake |
| `source` | enum `PARTNER_API`, `BROKER_FILE` | Channel |
| `externalReference` | string | Sender's own claim number; with `source` the duplicate-check key |
| `policyNumber` | string | Format `POL-` + 8 digits |
| `lossDate` | date | Not in the future |
| `reportedAt` | timestamp | When claimbridge received it |
| `lossType` | enum `WATER`, `FIRE`, `STORM`, `THEFT`, `GLASS`, `OTHER` | |
| `claimedAmount` | decimal + currency (EUR) | > 0 |
| `description` | string, max 2,000 chars | |
| `policy` | object, filled by enrichment | holder, status, coverage period, product |
| `outcome` | enum `ACCEPTED`, `REVIEW`, `REJECTED` + reasons | Filled by the router |

### Channel mappings (Message Translator)

Each intake translates its own format; the mapper never rejects. Values it cannot map become empty
and are reported by validation, so the caller gets every business problem at once.

Before mapping, the partner JSON binding answers `400` when the body is missing, is not JSON, or a field
has the wrong type (date not ISO `yyyy-MM-dd`, amount not a number). Unknown fields are ignored, so a
partner can add fields without breaking the integration.

| Partner JSON | Canonical field | Rule |
|--------------|-----------------|------|
| – | `claimId` | new UUID |
| – | `source` | `PARTNER_API` |
| `claimNumber` | `externalReference` | as is |
| `policyNo` | `policyNumber` | as is |
| `dateOfLoss` (ISO date) | `lossDate` | as is |
| – | `reportedAt` | time of receipt |
| `category` | `lossType` | case-insensitive enum name; unknown → empty |
| `amount.value`, `amount.currency` | `claimedAmount` | missing `amount` → empty |
| `description` | `description` | as is |

The broker CSV mapping is added with the batch intake.

## 8.2 Error handling

| Error | Handling | Result |
|-------|----------|--------|
| Business validation fails | No retry | `claims.rejected` with reason code; REST caller gets `400` with all errors |
| Policy unknown (SOAP fault `PolicyNotFound`) | No retry | `claims.rejected`, reason `UNKNOWN_POLICY` |
| PolicyCore timeout / 5xx | Retry 2× with backoff, circuit breaker | Fallback: `claims.review`, reason `POLICY_CHECK_PENDING` |
| Kafka unavailable | Retry with backoff | Then Dead Letter Channel: claim stored in the `dead_letter` table for replay; REST caller gets `503` |
| Database unavailable | Retry with backoff | REST caller gets `503`; the broker file stays in the inbox and is picked up again |
| Unparsable CSV file | No retry | File moves to `.error`, summary records the failure |

Rule: business errors are answered, technical errors are retried, nothing is dropped silently.

## 8.3 Traceability

- Every claim gets a correlation ID: the partner's `X-Correlation-Id` header if given and not blank, otherwise the `claimId`.
- Other request headers are dropped at intake, so they neither come back in the response nor travel with the claim.
  The REST response returns it in the `X-Correlation-Id` header and in the receipt body.
- The ID travels as a Camel header, is written to the logging MDC, sent as Kafka header and stored in the audit table.
- Logs are structured (JSON) so one ID finds every line of one claim.

## 8.4 Configuration

All environment-specific values (URLs, topics, thresholds such as the 2,000 EUR review limit) are
`@ConfigurationProperties` with defaults in `application.yml` and overrides by environment variables.

## 8.5 Testing

| Level | Tool | What |
|-------|------|------|
| Unit | JUnit 5, AssertJ | Mapping, validation, routing rules |
| Route | `@CamelSpringBootTest`, `AdviceWith`, `MockEndpoint` | One route at a time, external endpoints replaced |
| Integration | Testcontainers (PostgreSQL, Kafka), WireMock | Whole flow against real infrastructure |
| Contract | WSDL in the repository, generated client | PolicyCore interface |

CI (GitHub Actions) runs all levels on every push.

## 8.6 Observability

Spring Boot Actuator health (including Camel route status), Micrometer metrics for every route
(exchanges, failures, processing time) in Prometheus format.

Metrics are **pulled**: Prometheus scrapes `/actuator/prometheus` every 15–30 s. claimbridge needs no
address or credentials of the monitoring system, and a failed scrape is itself an alert signal.
Distributed traces pushed over OTLP to an OpenTelemetry Collector are a possible later extension.
