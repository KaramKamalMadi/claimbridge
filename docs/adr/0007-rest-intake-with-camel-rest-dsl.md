# 0007. REST intake with the Camel REST DSL on platform-http

- Status: accepted
- Date: 2026-12-26

## Context

Partners report claims with `POST /claims`. The endpoint has to hand the claim to the Camel flow
(validation, duplicate check, enrichment) and answer with the claim ID. Spring Boot already runs an
embedded web server for Actuator.

## Decision

The endpoint is declared with the Camel REST DSL and served by `camel-platform-http` on the Spring
Boot web server, with JSON binding to a partner DTO and an OpenAPI 3 document at `/api-doc`.
Two routes split the work: `partner-api` speaks HTTP (receipt, status `202`), `partner-intake`
translates the partner format into the canonical claim and passes it on.

## Alternatives considered

| Option | Why not |
|--------|---------|
| Spring `@RestController` calling a `ProducerTemplate` | Works, but the entry point lives outside the routes; the flow is no longer readable in one place and route tests cannot cover the HTTP mapping. |
| `camel-servlet` | Older servlet-based component with its own `/camel/*` path; platform-http is the current default on Spring Boot. |
| Contract-first with `rest-openapi` (OpenAPI file generates the endpoints) | Better for a large public API; for one operation the DSL-first document is enough. Can be switched later. |

## Consequences

- The same port (8080) serves the API and Actuator.
- Camel's JSON binding uses Jackson 2 while Spring Boot 4 uses Jackson 3; Camel's Jackson is configured
  separately under `camel.dataformat.jackson` (Java time module, ISO dates). See risk 5 in arc42 section 11.
- A missing body, malformed JSON or a wrongly typed field is answered with `400` before mapping; unknown
  fields are ignored (`FAIL_ON_UNKNOWN_PROPERTIES` off) so partners can extend their payload.
- Only `X-Correlation-Id` is kept from the request headers; platform-http would otherwise echo them back.
