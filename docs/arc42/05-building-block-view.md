# 5. Building block view

## 5.1 Level 1: containers

![Containers](../c4/images/structurizr-Containers.svg)

| Building block | Responsibility |
|----------------|----------------|
| claimbridge service | All routes: intake, translation, validation, duplicate check, enrichment, routing, events, audit. |
| claimbridge database | Claims, duplicate-check keys, audit trail, batch summaries. Schema owned by the service (Flyway). |
| Broker inbox | Folder the batch route polls. |

## 5.2 Level 2: claimbridge service

![Components](../c4/images/structurizr-Components.svg)

| Component | Responsibility | Camel / Spring building block |
|-----------|----------------|-------------------------------|
| REST intake route | Accepts `POST /claims`, translates partner JSON to `Claim`, answers with the claim ID. | REST DSL, `direct:` route |
| Batch intake route | Polls the inbox, reads CSV, splits into rows, translates each row to `Claim`. | `file:`, CSV data format, Splitter |
| Validation | Mandatory fields, amount > 0, loss date not in the future. | Spring bean called from the route |
| Duplicate check | Lets a claim through only once per source and external reference; reports duplicate batch rows to the batch summary. | Idempotent Consumer, JDBC repository |
| Policy enrichment | Calls PolicyCore `GetPolicy`, merges the result into the claim. | Content Enricher, CXF, Resilience4j |
| Claim router | Applies the routing rules from [1.1](01-introduction-and-goals.md). | Content-Based Router (`choice()`) |
| Event publisher | Publishes the claim to the topic of its outcome; the single point every accepted, review and rejected claim passes. Reports the outcome of batch rows to the batch summary. | `kafka:` endpoint |
| Audit | Stores a copy of every published claim and outcome without slowing the main flow. | Wire Tap from the publisher |
| Batch summary | Collects the final outcome of every row of a file, correlated by file name; when all rows are reported, writes the counts. | Aggregator |

The claim flows through the components as a **pipeline**: every component hands the claim to the next
one, and only the last steps (event publisher, duplicate check) report to the batch summary, so the
summary only ever sees final outcomes.

How the batch summary knows a file is complete: the batch intake route sets two headers on every row,
`batchId` (file name) and `batchSize` (number of rows). The Aggregator correlates on `batchId` and
completes when it has received `batchSize` outcomes, with a completion timeout as a safety net:

```java
from("direct:batch-outcome")
    .aggregate(header("batchId"), new OutcomeCountStrategy())
        .completionSize(header("batchSize"))
        .completionTimeout(Duration.ofMinutes(10).toMillis())
    .bean(BatchSummaryWriter.class);
```

Packages (by feature, not by layer); `policy` follows with the enrichment, the others exist:

```
com.claimbridge
├── claim        canonical model, validation, routing rules
├── intake.rest  REST routes, partner DTO and mapper
├── intake.batch file route, CSV mapping, batch summary
├── policy       PolicyCore client and enrichment
├── outcome      event publishing and audit
└── support      correlation ID, error handling, configuration
```

### REST intake routes

| Route | From | Does | To |
|-------|------|------|----|
| `partner-api` | `POST /claims` (REST DSL, JSON binding) | Calls `partner-intake` and waits for the pipeline; answers `400` with reasons if rejected, else `202` with the receipt | HTTP response |
| `partner-intake` | `direct:partner-intake` | Maps the partner JSON to `Claim` (Message Translator), sets the correlation ID | `validation` |

Keeping HTTP and translation apart lets every later step attach to `partner-intake` and be tested with
`AdviceWith` without HTTP ([ADR 0007](../adr/0007-rest-intake-with-camel-rest-dsl.md)).

### Pipeline routes (current state)

| Route | From | Does | To |
|-------|------|------|----|
| `batch-intake` | inbox folder (`*.csv`, UTF-8) | Reads the file, checks the header, splits it into rows (Splitter), maps each row with `BrokerCsvMapper`, sets the correlation ID | `validation` per row; file to `.done`, or `.error` if it cannot be read |
| `validation` | `direct:validation` | `ClaimValidator`: all business rules, rejected claims get every reason code ([ADR 0008](../adr/0008-business-validation-with-reason-codes.md)) | rejected → `claim-publisher`, valid → `routing` |
| `routing` | `direct:routing` | `ClaimRouter`: amount above limit or late report → review, else accepted | `claim-publisher` |
| `claim-publisher` | `direct:publish` | Single end of the pipeline; logs decision and reasons | Kafka (planned) |

The pipeline is built end to end first and grows inward: the duplicate check and the policy enrichment
are inserted between `validation` and `routing`, the policy rules are added to the router, and the
publisher sends to Kafka instead of logging.
