# 0004. WSDL-first SOAP client with Camel CXF

- Status: accepted
- Date: 2026-12-25

## Context

PolicyCore offers policy lookup only as a SOAP 1.1 service described by a WSDL. Its faults
(`PolicyNotFound`) must be told apart from technical failures.

## Decision

Keep the WSDL in the repository (`src/main/resources/wsdl/policycore.wsdl`), generate Java classes at
build time, and call PolicyCore through the `camel-cxf-soap` component in POJO mode.

## Alternatives considered

| Option | Why not |
|--------|---------|
| Spring-WS client (`WebServiceTemplate`) | Works well, but leaves the Camel route model for one call. |
| Plain JAX-WS client in a bean | Same; retries and circuit breaker would be coded outside Camel. |
| `camel-http` with hand-written XML | No contract checking, fault handling by string parsing. |

## Consequences

- Typed request, response and fault classes; a contract change breaks the build, not production.
- Code generation adds a step to the build: the Gradle task `wsdl2java` runs CXF's `WSDLToJava` (same CXF version as
  Camel) into `build/generated/sources/cxf`. Generated code is never committed; it is rebuilt from the WSDL.
  `CodegenVersionTest` fails when the CXF version on the runtime classpath (from Camel) differs from the
  code generation version, so an upgrade cannot drift silently.
  A plain `JavaExec` task was chosen over a third-party Gradle plugin to avoid one more dependency on a plugin
  that has to keep up with Gradle releases.
- Retries and the circuit breaker are configured in the route like everything else.
- The call is wrapped in a Content Enricher (`enrich` with an aggregation strategy): the claim stays the
  message, the policy is merged into it. The typed fault `PolicyNotFoundFault` becomes the business result
  "rejected, `UNKNOWN_POLICY`"; every other failure is retried and, if it persists, becomes "policy
  unavailable" through the circuit breaker, so the claim goes to review (ADR 0010).
