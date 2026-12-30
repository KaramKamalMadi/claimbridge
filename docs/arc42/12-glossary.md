# 12. Glossary

| Term | Meaning |
|------|---------|
| Claim / first notice of loss | The first report of damage by or for a policy holder. |
| Policy | Insurance contract identified by a policy number. |
| Coverage period | Time span in which the policy covers losses. |
| Broker | Intermediary who sells policies and reports claims for customers. |
| Partner system | External system (portal, app) that reports claims over the API. |
| PolicyCore | Fictional legacy policy administration system with a SOAP interface. |
| Canonical model | One shared data format that every channel is translated into. |
| Outcome | Result of routing: accepted, review or rejected. |
| EIP | Enterprise Integration Patterns (Hohpe, Woolf); Camel implements them. |
| Route | A Camel flow from one endpoint through processing steps to other endpoints. |
| Idempotent consumer | Pattern that processes a message only once, using a stored key. |
| Aggregator | Pattern that collects related messages and combines them into one. Here the Splitter's own aggregation strategy combines the row outcomes of one file into the batch summary (Composed Message Processor). |
| Dead Letter Channel | Where messages go that could not be processed after retries. Here: the table `dead_letter` for broker rows whose event could not be published to Kafka. |
| Correlation ID | ID that links all logs, events and audit entries of one claim. |
