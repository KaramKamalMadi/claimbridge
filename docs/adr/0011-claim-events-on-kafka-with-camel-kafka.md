# 0011. Claim events on Kafka with Camel Kafka

- Status: accepted
- Date: 2026-12-29

## Context

Kafka is the insurer's event backbone (constraint, arc42 2). Claims handling, the review workbench and
others consume claimbridge's outcomes (F8, arc42 3). claimbridge must not know these consumers, and a
claim may only count as received once its event is safely on Kafka (the duplicate-check key is confirmed
after publishing, ADR 0009).

## Decision

- **One topic per decision:** `claims.accepted`, `claims.review`, `claims.rejected` (configurable under
  `claimbridge.events`). A consumer subscribes to the outcome it handles.
- **Event = canonical claim as JSON** (ADR 0002), including `outcome.decision` and `outcome.reasons`,
  marshalled with Camel's Jackson configuration (ISO dates).
- **Key = claim ID**, so all events of one claim land in the same partition in order. Delivery is
  at-least-once; since a claim resent after a failed publish gets a new claim ID, consumers de-duplicate by
  `source` + `externalReference` (arc42 11 risk 1).
- **Header `X-Correlation-Id`** carries the correlation ID (arc42 8.3). Camel headers are not sent.
- **Synchronous from the claim's point of view:** the pipeline waits for the broker's acknowledgement
  (`acks=all`, idempotent producer). A failed send fails the claim, so the duplicate-check key is released.
  The send is synchronous (`camel.component.kafka.synchronous: true`): the claim stays on its thread instead
  of continuing on the Kafka producer's callback thread, which keeps the correlation ID in the logging MDC
  correct (arc42 8.3). `linger-ms: 0`: with one record per send there is nothing to batch, and the default
  5 ms linger only delayed every claim (10,000 broker rows: 155 s with the default, 93 s without; arc42 10.3).
- **Retries by the Kafka producer**, not by Camel redelivery: `delivery.timeout.ms` 15 s,
  `max.block.ms` 5 s. A Camel retry would run the whole pipeline again, including the PolicyCore call.
- The publisher sends a **copy** of the exchange (Content Enricher with "use original"), so the claim stays
  the body and no Kafka headers leak into the REST response.
- Client: the Camel Kafka component (`camel-kafka-starter`), like every other endpoint of the service.

## Alternatives considered

| Alternative | Why not |
|-------------|---------|
| One topic `claims` with the decision in the event | Every consumer reads and filters all events; access rights per outcome are not possible. |
| Spring for Apache Kafka (`KafkaTemplate`) | Works, but the send would sit outside the route; Camel already gives retries, error handling and tests for endpoints (ADR 0001). |
| Avro or JSON Schema with a schema registry | Right for a production backbone; out of scope here. The canonical model is the contract and must stay backward compatible (ADR 0002). |
| Fire-and-forget send | Fast, but a lost event would leave a confirmed key: the claim would count as received and never reach a consumer. |
| Transactional outbox | Removes the gap between database and Kafka (risk 1), at the cost of a relay process. Possible later. |

## Consequences

- Intake latency includes the Kafka acknowledgement (milliseconds normally, up to about 20 s when Kafka is
  unavailable: 5 s waiting for the broker plus the 15 s delivery timeout).
- If Kafka is unavailable, the claim fails after the producer's timeouts; handling that failure is the
  Dead Letter Channel (arc42 8.2).
- Topics are created on first use in the local Compose setup (broker default); a real environment
  provisions them with partitions, replication and retention.
