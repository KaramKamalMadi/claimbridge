# 1. Introduction and goals

## 1.1 Requirements overview

A property and casualty insurer receives first notices of loss (claims) through two channels:

- **Partner systems** (comparison portals, partner apps) report single claims online.
- **Insurance brokers** send daily CSV files with many claims.

Today every channel is connected point to point to the claims handling system, and each connection
checks claims differently. claimbridge puts one integration layer in between.

| ID | Requirement |
|----|-------------|
| F1 | Accept claims over REST (`POST /claims`, JSON) and confirm receipt with a claim ID. |
| F2 | Accept broker CSV files from an inbox folder and process every row as a claim. |
| F3 | Translate every channel format into one canonical claim. |
| F4 | Reject claims with missing or invalid data, with a reason the sender can act on. |
| F5 | Process a claim only once, even if the same claim is delivered again. |
| F6 | Enrich every claim with policy data (holder, coverage, status) from PolicyCore over SOAP. |
| F7 | Decide the outcome: **accepted** (automatic settlement), **review** (manual check) or **rejected**. |
| F8 | Publish the outcome as an event to Kafka (`claims.accepted`, `claims.review`, `claims.rejected`). |
| F9 | Keep an audit trail of every published claim and its outcome. |
| F10 | Write one summary per broker file (rows read, accepted, review, rejected, duplicate, dead-lettered), based on the final outcome of every row. |

Routing rules (F7):

| Condition | Outcome |
|-----------|---------|
| Validation fails, policy unknown or policy not active on the loss date | rejected |
| Claimed amount above 2,000 EUR, or loss reported more than 30 days after the loss date | review |
| PolicyCore unavailable after retries | review (reason `POLICY_CHECK_PENDING`) |
| Everything else | accepted |

## 1.2 Quality goals

| Priority | Quality goal | Motivation |
|----------|--------------|------------|
| 1 | **Reliability** – no claim is lost, none is processed twice | A lost claim is a regulatory and customer problem; a duplicate can cause a double payment. |
| 2 | **Resilience** – intake keeps working when PolicyCore is down | PolicyCore is a legacy system with maintenance windows and slow responses. |
| 3 | **Traceability** – every claim can be followed from intake to outcome | Claims handlers and auditors must answer "where is claim X and why?". |
| 4 | **Changeability** – a new channel can be added without touching the others | New partners join regularly. |
| 5 | **Testability** – every route can be tested without the external systems | Fast feedback, no dependency on PolicyCore test environments. |

Details and scenarios: [section 10](10-quality-requirements.md).

## 1.3 Stakeholders

| Role | Expectation |
|------|-------------|
| Claims department | Fewer manual checks; large and suspicious claims still reach a person. |
| Partner and broker management | Partners get a clear answer and reason for every claim. |
| Operations | Health, metrics and clear failure signals; easy to restart. |
| Developers | Each route understandable and testable on its own. |
| Auditors / compliance | Complete audit trail per claim. |
| Recruiters and reviewers of this repository | Clear documentation, runnable with Docker Compose and Gradle. |

This is a portfolio project. The insurer, the partners and PolicyCore are fictional; no real data is used.
