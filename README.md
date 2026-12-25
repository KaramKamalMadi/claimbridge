# claimbridge

An insurance claims integration hub built with Spring Boot and Apache Camel.

claimbridge accepts claims from partner systems (REST), broker batch files (CSV) and enriches them
with policy data from a legacy policy administration system (SOAP). It validates, de-duplicates and
routes every claim and publishes the result as an event to Kafka.

> Status: architecture first. The code starts after the architecture documentation is agreed.

## Overview

![System context](docs/c4/images/structurizr-SystemContext.svg)

## Documentation

- [Architecture documentation (arc42)](docs/arc42/README.md)
- [Architecture decisions](docs/adr/README.md)
- [C4 model (Structurizr DSL)](docs/c4/README.md)

## Planned stack

Java 21 · Spring Boot 4.1 · Apache Camel 4.22 · PostgreSQL · Apache Kafka · Docker Compose
