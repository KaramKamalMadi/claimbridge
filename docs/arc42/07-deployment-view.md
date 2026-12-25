# 7. Deployment view

## 7.1 Local (Docker Compose)

![Local deployment](../c4/images/structurizr-LocalDeployment.svg)

| Node | Image | Purpose |
|------|-------|---------|
| claimbridge | built from this repository (`bootBuildImage` or Dockerfile), Java 21 JRE | The service |
| postgres | `postgres:17` | Database |
| kafka | `apache/kafka` (KRaft) | Event backbone |
| kafka-ui | `kafbat/kafka-ui` | Look at topics and events |
| policycore-mock | `wiremock/wiremock` | Simulates PolicyCore, including slow responses and faults |

`docker compose up` starts everything. Ports and volumes are documented in the README once the compose file exists.

A production deployment (Kubernetes, managed Kafka) is out of scope for this project.
