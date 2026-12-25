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
| Duplicate check | Lets a claim through only once per source and external reference. | Idempotent Consumer, JDBC repository |
| Policy enrichment | Calls PolicyCore `GetPolicy`, merges the result into the claim. | Content Enricher, CXF, Resilience4j |
| Claim router | Applies the routing rules from [1.1](01-introduction-and-goals.md). | Content-Based Router (`choice()`) |
| Event publisher | Publishes the claim with its outcome to the topic of the outcome. | `kafka:` endpoint |
| Audit | Stores a copy of every claim and outcome without slowing the main flow. | Wire Tap |
| Batch summary | Counts outcomes per file and stores one summary when the file is complete. | Aggregator |

Planned packages (by feature, not by layer):

```
com.claimbridge
├── claim        canonical model, validation, routing rules
├── intake.rest  REST route and partner DTOs
├── intake.batch file route, CSV mapping, batch summary
├── policy       PolicyCore client and enrichment
├── outcome      event publishing and audit
└── support      correlation ID, error handling, configuration
```
