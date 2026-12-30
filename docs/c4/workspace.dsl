workspace "claimbridge" "Insurance claims integration hub" {

    !identifiers hierarchical

    model {
        partner = softwareSystem "Partner system" "Comparison portals and partner apps that report claims online." "External"
        broker = person "Insurance broker" "Delivers claims in daily CSV batch files."
        policyCore = softwareSystem "PolicyCore" "Legacy policy administration system. Offers policy lookup over SOAP." "External,Legacy"
        claimsHandling = softwareSystem "Claims handling system" "Settles accepted claims." "External"
        reviewWorkbench = softwareSystem "Review workbench" "Claims handlers check large or suspicious claims manually." "External"
        monitoring = softwareSystem "Monitoring" "Prometheus and Grafana run by operations." "External"

        claimbridge = softwareSystem "claimbridge" "Accepts, validates, de-duplicates, enriches and routes insurance claims." {
            app = container "claimbridge service" "Intake routes, canonical mapping, enrichment, routing, events." "Java 21, Spring Boot 4.1, Apache Camel 4.22" {
                restIntake = component "REST intake route" "POST /claims, maps partner JSON to the canonical claim." "Camel REST DSL"
                fileIntake = component "Batch intake route" "Reads broker CSV files, splits them into rows, maps rows to the canonical claim." "Camel file, CSV, Splitter"
                validation = component "Validation" "Checks mandatory fields and value ranges." "Spring bean"
                dedup = component "Duplicate check" "Stops claims already received from the same source; marks duplicates with the first claim ID." "Camel Idempotent Consumer"
                enrichment = component "Policy enrichment" "Looks up the policy in PolicyCore, with retry and circuit breaker." "Camel CXF, Resilience4j"
                router = component "Claim router" "Decides accepted, review or rejected." "Spring bean"
                publisher = component "Event publisher" "Publishes the claim to the topic of its outcome (accepted, review, rejected)." "Camel Kafka"
                audit = component "Audit" "Records every published claim and its outcome." "Camel Wire Tap"
                batchSummary = component "Batch summary" "Counts the final outcome of every row as the Splitter finishes it; writes the counts per file." "Camel Splitter aggregation strategy"
            }
            db = container "claimbridge database" "Duplicate-check keys, dead letters, audit trail, batch summaries." "PostgreSQL" "Database"
            inbox = container "Broker inbox" "Folder where broker CSV files arrive." "File share" "Folder"
        }

        kafka = softwareSystem "Kafka" "Event backbone of the insurer. Topics claims.accepted, claims.review, claims.rejected." "External,Queue"

        partner -> claimbridge.app.restIntake "Reports claims" "JSON/HTTP (HTTPS in production)"
        broker -> claimbridge.inbox "Uploads CSV files" "SFTP"
        claimbridge.app.fileIntake -> claimbridge.inbox "Polls and moves processed files" "File"
        claimbridge.app.restIntake -> claimbridge.app.validation "Sends canonical claim"
        claimbridge.app.fileIntake -> claimbridge.app.validation "Sends canonical claim per row"
        claimbridge.app.validation -> claimbridge.app.dedup "Sends valid claim"
        claimbridge.app.dedup -> claimbridge.db "Stores and checks keys" "JDBC"
        claimbridge.app.dedup -> claimbridge.app.enrichment "Sends new claim"
        claimbridge.app.enrichment -> policyCore "Looks up policy" "SOAP 1.1/HTTP (HTTPS in production)"
        claimbridge.app.enrichment -> claimbridge.app.router "Sends enriched claim"
        claimbridge.app.router -> claimbridge.app.publisher "Sends claim with outcome (accepted, review, rejected)"
        claimbridge.app.validation -> claimbridge.app.publisher "Sends invalid claim as rejected"
        claimbridge.app.enrichment -> claimbridge.app.publisher "Sends claim with unknown policy as rejected"
        claimbridge.app.publisher -> claimbridge.db "Writes dead letters (broker rows)" "JDBC"
        claimbridge.app.audit -> claimbridge.db "Writes audit entry" "JDBC"
        claimbridge.app.publisher -> claimbridge.app.audit "Copies claim and outcome" "Wire Tap"
        claimbridge.app.fileIntake -> claimbridge.app.batchSummary "Hands over every finished row"
        claimbridge.app.batchSummary -> claimbridge.db "Writes counts per file after the last row" "JDBC"
        claimbridge.app.publisher -> kafka "Publishes claim events" "Kafka"
        claimsHandling -> kafka "Consumes claims.accepted" "Kafka"
        reviewWorkbench -> kafka "Consumes claims.review" "Kafka"
        monitoring -> claimbridge.app "Scrapes metrics and health (pull)" "HTTP GET /actuator/prometheus"

        deploymentEnvironment "Local" {
            deploymentNode "Developer machine" "" "Linux / WSL2" {
                deploymentNode "JVM" "" "Java 21, ./gradlew bootRun or java -jar (container image planned)" {
                    containerInstance claimbridge.app
                }
                deploymentNode "data/inbox" "" "Local folder" {
                    containerInstance claimbridge.inbox
                }
                deploymentNode "Docker Compose" "" "compose.yaml" {
                    deploymentNode "postgres" "" "Docker container, postgres:17" {
                        containerInstance claimbridge.db
                    }
                    deploymentNode "kafka" "" "Docker container, apache/kafka:4.4 (KRaft)" {
                        softwareSystemInstance kafka
                    }
                    deploymentNode "policycore-mock" "" "Docker container, WireMock" {
                        softwareSystemInstance policyCore
                    }
                }
            }
        }
    }

    views {
        systemContext claimbridge "SystemContext" "Who sends claims to claimbridge and who receives the results." {
            include *
            include claimsHandling reviewWorkbench
            autoLayout lr
        }

        container claimbridge "Containers" "The parts of claimbridge and the systems they talk to." {
            include *
            autoLayout lr
        }

        component claimbridge.app "Components" "Camel routes and beans inside the claimbridge service." {
            include *
            autoLayout lr
        }

        deployment claimbridge "Local" "LocalDeployment" "Local run with Docker Compose." {
            include *
            autoLayout lr
        }

        styles {
            element "Element" {
                color #ffffff
            }
            element "Person" {
                shape Person
                background #08427b
            }
            element "Software System" {
                background #1168bd
            }
            element "External" {
                background #999999
            }
            element "Legacy" {
                background #7a5c3e
            }
            element "Container" {
                background #438dd5
            }
            element "Component" {
                background #85bbf0
                color #000000
            }
            element "Database" {
                shape Cylinder
            }
            element "Queue" {
                shape Pipe
            }
            element "Folder" {
                shape Folder
            }
        }
    }
}
