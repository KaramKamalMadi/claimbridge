# 7. Deployment view

## 7.1 Local (Docker Compose)

![Local deployment](../c4/images/structurizr-LocalDeployment.svg)

| Node | Image | Host port | Purpose | Since |
|------|-------|-----------|---------|-------|
| claimbridge | built from this repository, Java 21 JRE | 8080 | The service | planned; runs with `./gradlew bootRun` until then |
| postgres | `postgres:17` | 5433 | Database (db, user and password `claimbridge`) | M1 |
| kafka | `apache/kafka:4.4.0` (KRaft, single node) | 9092 | Event backbone | M1 |
| kafka-ui | `kafbat/kafka-ui:v1.5.1` | 8081 | Look at topics and events | M1 |
| policycore-mock | `wiremock/wiremock:3.13.3` | 8089 | Simulates PolicyCore with the mappings in [`wiremock/policycore`](../../wiremock/policycore/README.md) (also used by the tests) | M5 |

The service needs the database at startup (Flyway migrates the schema), so start the infrastructure first.
`docker compose up -d --wait` starts the infrastructure in [`compose.yaml`](../../compose.yaml) and waits for the
health checks. Postgres uses host port 5433 so it does not clash with a local PostgreSQL on 5432.
The broker inbox is the folder `claimbridge.intake.inbox` (default `data/inbox`, git-ignored); processed
files move to `data/inbox/.done`, unreadable ones to `data/inbox/.error`.
Kafka has two listeners: `localhost:9092` for the service on the host and `kafka:29092` for other containers.
The topics `claims.accepted`, `claims.review` and `claims.rejected` are created on first use (broker default);
kafka-ui on http://localhost:8081 shows them and their events.

A production deployment (Kubernetes, managed Kafka) is out of scope for this project.
