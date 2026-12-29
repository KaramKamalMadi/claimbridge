# 0010. PolicyCore resilience with the Camel Circuit Breaker EIP and Resilience4j

- Status: accepted
- Date: 2026-12-29

## Context

PolicyCore is a legacy system with maintenance windows and slow answers. Quality goal 2 (arc42 1.2) and
scenarios S1/S2 require that intake keeps working while PolicyCore is down, that claims then go to review
(`POLICY_CHECK_PENDING`) and that normal enrichment resumes without a restart. Without protection every
claim waits for the full timeout and its retries, and a broker file fails at the first unreachable call.

## Decision

- **Timeout:** the CXF HTTP conduit gets a connect and receive timeout of 3 s per attempt
  (`claimbridge.policycore.timeout`).
- **Retry:** the route `policy-call` retries technical errors 2× with exponential backoff (500 ms, 1 s).
  `PolicyNotFound` is handled in that route and returned as an answer (`PolicyLookup` "not found"), so it is
  neither retried nor counted as a failure. A policy with missing data (`UnexpectedPolicyDataException`) is
  not retried, since PolicyCore would send the same data again.
- **Circuit breaker:** the route `policy-lookup` wraps `policy-call` in Camel's `circuitBreaker()` EIP with
  Resilience4j: open when at least 50 % of the last 10 calls failed (minimum 5 calls), stay open 30 s, then
  let 1 trial call through. One retried lookup counts as one call.
- **Fallback:** when the call fails after its retries or the breaker is open, the lookup returns
  "unavailable"; the claim goes to review with `POLICY_CHECK_PENDING` and keeps any other review reasons.

## Alternatives considered

| Alternative | Why not |
|-------------|---------|
| Resilience4j time limiter as the timeout | Runs every call on an extra thread; the CXF socket timeout does the same without one and applies to each attempt. |
| Resilience4j retry module | Camel's EIP does not expose it; Camel redelivery is already how the routes retry. |
| Spring Cloud Circuit Breaker or Resilience4j annotations on a Java client | The SOAP call is a Camel endpoint; breaker and fallback would live outside the route that uses them (see ADR 0004). |
| Camel `faultToleranceConfiguration` (MicroProfile Fault Tolerance) | Same EIP, but brings SmallRye; Resilience4j is the more common choice with Spring Boot. |
| Fail the claim (REST `500`, broker file to `.error`) | Violates S1; one outage would also re-publish rows already sent from a broker file. |

## Consequences

- Until the breaker opens, an outage costs each claim 3 attempts plus 1.5 s backoff; an attempt ends after
  3 s without a connection or 3 s without data (not a total deadline per attempt). After that claims go to
  review at once.
- Review claims with `POLICY_CHECK_PENDING` have no policy data. Checking them again later is out of scope.
- Camel reads `waitDurationInOpenState` as a duration in milliseconds when given a plain number; the route
  passes the configured `Duration` in milliseconds, and a test pins the 30 s.
- PolicyCore cases are simulated in WireMock (`wiremock/policycore/README.md`): slow answer, failure that
  recovers, HTTP 503, fault without detail, policy without status.
