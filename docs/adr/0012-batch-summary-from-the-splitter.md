# 0012. Batch summary from the Splitter's aggregation strategy

- Status: accepted
- Date: 2026-12-30

## Context

F10 asks for one summary per broker file, based on the final outcome of every row (accepted, review,
rejected, duplicate), and scenario R2 asks that the counts always add up to the rows read. The first
design (arc42 5, until M6) was a separate **Aggregator**: the publisher and the duplicate check report
each row to `direct:batch-outcome`, the Aggregator correlates on a `batchId` header and completes after
`batchSize` rows, with a 10-minute completion timeout as a safety net.

While building M3–M6 it turned out that the batch route's Splitter processes the rows **synchronously**: a
row only counts as done when its whole pipeline, including the Kafka acknowledgement or the dead letter,
has finished. The Splitter therefore already knows every row's final outcome when it ends.

## Decision

The batch intake route passes an `AggregationStrategy` to the Splitter
(`split(body(), new OutcomeCountStrategy())`, pattern: Composed Message Processor). The strategy receives
every row's final exchange and counts it as duplicate (property `DUPLICATE_OF`), dead-lettered (property
`DEAD_LETTERED`) or by the claim's decision. After the last row the route writes one row to the table
`batch_summary` (status `DONE`). Any failure of the file (wrong header, broken CSV syntax, a row failing
with a technical error) writes a summary with status `FAILED`, zero counts and the error before the file
moves to `.error` (`onCompletion().onFailureOnly().modeBeforeConsumer()`). The counts are collected in a
fresh exchange, never in a row's exchange: a row handled by `onException` would otherwise pass its "handled" state to the file and stop the route after the split.

## Alternatives considered

| Alternative | Why not |
|-------------|---------|
| Separate Aggregator (`batchId`, `batchSize`, completion timeout) | Keeps the state of open files in memory (a restart loses it unless a persistent aggregation repository is added); needs the row count before splitting and a timeout guess; repeats what the Splitter already knows. |
| Counting with SQL afterwards (from audit and dead letters) | Depends on asynchronous writes (Wire Tap) being complete; duplicates are not in the audit. |
| Counters in the publisher and duplicate check | Spreads batch knowledge into components that should not know about files. |

## Consequences

- The summary is written in the same thread right after the last row; it is complete by construction and
  no timeout is needed.
- If a row fails with an unexpected technical error, the strategy keeps the exception; the file moves to
  `.error` with a `FAILED` summary. Its counts are zero, since the counts of the rows before the failure are
  lost with the failed exchange; those rows are in `claim_audit` (arc42 11, risk 7).
- If writing the summary itself fails, the file moves to `.error` although its rows were processed.
- The file name is kept in an exchange property from the start: after the split the counting exchange's
  headers replace the file's headers, so `CamelFileName` is gone.
- The summary is stored in claimbridge's database; sending it to the broker is out of scope.
