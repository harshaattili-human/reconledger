# HTTP API

Base URL: `http://127.0.0.1:8081`. Requests and responses use JSON; validation and
domain errors use Spring `ProblemDetail` (`application/problem+json`).

Examples below use the unauthenticated loopback demo. The [secured profile](authentication.md)
requires bearer tokens with endpoint scopes and derives reviewer identity from `sub`.
Invalid authentication returns 401; insufficient scopes return 403. Unavailable
token verification returns a fixed 503 problem body with no-store and no bearer
challenge or retry delay; see [JWKS failures](jwks-rotation.md). These responses
originate in security filters, before MVC. Each token needs an issuer-signed `tenant_id`; data and keys are
scoped to that tenant. See [the tenant contract](tenants.md). Foreign IDs return 404.

Every response that reaches the application filter includes a server-generated
`X-Request-ID`, including security rejections and unmapped routes. A supplied value
is replaced at this service boundary.
The ID correlates the response with the service's minimal route-template completion
event; it is not an idempotency key or authorization credential. See the
[diagnostic field and redaction contract](request-diagnostics.md).

Every `/api` response also includes `Cache-Control: no-store`, including successful
reads/writes, validation errors and authentication/scope failures. Health and static
review assets are outside the API-prefix [response-storage policy](response-caching.md);
their existing framework cache headers are unchanged.

## Optional request rate limit

When enabled, mapped API requests share a process-wide token bucket. An additional
opt-in bucket can bound each verified tenant's burst before the process budget is charged. Exhaustion
returns 429 with `Retry-After` and `Cache-Control: no-store` before parsing or
controller work; rejected writes do not reserve keys or change review state.
Authentication/scope failures retain 401/403. See [configuration, retry semantics
and limitations](rate-limits.md). Both policies are disabled by default. The tenant
budget reduces one tenant's burst share but is not fair queuing or a distributed quota.

JSON object field names must occur once within each object, including nested
records. Duplicate names (even identical values or equivalent escaped names) return
400 before database writes. See [the parser contract and checks](json-input.md).

## Request body limit

An independent opt-in [concurrent API cap](concurrency-limits.md) rejects excess
mapped requests with 503/no-store before parsing or rate charging. Its detail says
no operation was started; existing admitted work retains its slots through response
serialization. It has no predictable retry delay and does not add automatic retries.
An optional lower per-tenant ceiling uses the verified tenant claim; both ceilings
return the same 503 contract. It does not reserve slots or change the shared rate budget.

Batch creation and review requests accept at most **524,288 bytes (512 KiB)**,
including JSON whitespace, encoded field names and values. The bound applies to
both `Content-Length` and chunked HTTP/1.1 bodies. Larger bodies return 413 with
problem details before JSON parsing or any database write; a rejected creation does
not reserve its idempotency key. The same key can be retried with a smaller body.
Content encoding must be absent or `identity`; gzip and other encodings return 415.

The 500-record-per-side and field-length validation still apply after parsing and
return 400. Pretty-printed synthetic input with 1,000 records, maximum-length ASCII
identifiers and boundary decimal values is covered by the HTTP tests. Excessive
whitespace or escaping may exceed the byte bound even for otherwise valid values.
This is a body bound for mapped JSON write endpoints, not a rate limit or a total
process-memory guarantee. See [the implementation and limits](request-bounds.md).
An independent opt-in [upload-inactivity timeout](upload-timeouts.md) can close a
connection that stops delivering body bytes. It does not promise a JSON error or
limit the total duration of a body that continues to make progress.

## Create or replay a batch

```bash
curl -i -X POST http://127.0.0.1:8081/api/batches \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: example-mixed-batch-v1' \
  --data-binary @examples/mixed-batch.json
```

Use a different key for a genuinely new batch within the current tenant. The key is 8–80 characters from
letters, digits, `.`, `_`, `:`, `-`. Store it before sending the request so a network
timeout can be retried safely.

| Field | Contract |
| --- | --- |
| businessDate | Required JSON string in `yyyy-MM-dd` form, such as `"2026-10-03"`; no time or timezone |
| currency | Required three uppercase letters; one label for the entire batch |
| leftRecords / rightRecords | Required arrays, 0–500 records each; at least one record overall |
| recordId | Unique within its side, 1–80 letters/digits or `._:/-` |
| reference | Case-sensitive, same character/length rules as recordId; duplicates become exceptions |
| amount | Required decimal, absolute value at most `999999999999.99`, exactly representable to two decimal places |

Amounts can be decimal JSON numbers or decimal strings. Strings help callers avoid
binary floating-point conversion before transmission. Responses use JSON numbers;
clients should decode amounts as decimals if doing arithmetic. Unknown request fields
are rejected. Source `recordId` and `reference` must be JSON strings on both sides. They are not
trimmed, converted from numbers, or case-normalized. For example, `"042"` and
`"42"` are distinct references; an unquoted `42` is invalid even on a replay.
A rejected input does not reserve its idempotency key.

The response contains a batch `id`, `businessDate`, `currency`, creation time, counts
for all five outcomes, and results ordered by reference using case-sensitive ASCII
order (the identifiers permit ASCII characters only). Source evidence within each
side is ordered by record ID under the same rule. This order is independent of the
database locale. Each result has its own
`id`, `outcome`, `reviewState`, `version`, optional `resolutionNote`, and original
left/right records. Both creation and replay return the same path in `Location`:
`/api/batches/{id}` at the root or, for example, `/ledger/api/batches/{id}` with
the servlet context path set to `/ledger`.

| Status | Meaning |
| --- | --- |
| 201 | New batch committed; `Idempotency-Replayed: false` |
| 200 | Equivalent key/content replay; `Idempotency-Replayed: true` |
| 400 | Invalid JSON, input bounds, amount, record IDs, or missing/invalid key |
| 409 | Key already belongs to a different normalized batch |
| 413 | JSON body exceeds 524,288 bytes; no batch committed |
| 415 | Unsupported content encoding or media type |
| 503 | Database operation failed; retry creation with the same key |

## Fetch a batch or result

`GET /api/batches/{id}` and `GET /api/results/{id}` return 200 or 404. IDs come from
creation responses; missing IDs do not create resources.

## Browse batches

`GET /api/batches?limit=50&businessDate=2026-10-03&currency=USD` returns batch
summaries in descending sequence order. All filters are optional; combine date and
currency to narrow the list. Open a summary's `id` with `GET /api/batches/{id}` for
the full source evidence and results.

| Parameter | Contract |
| --- | --- |
| `limit` | Default 50; integer from 1 to 100 |
| `beforeSequence` | Optional positive signed 64-bit integer; exclusive upper bound |
| `businessDate` | Optional exact calendar date (`yyyy-MM-dd`); offsets, time zones and padding return 400 |
| `currency` | Optional exact three-uppercase-letter label; no case normalization |

The response is `{batches, nextBeforeSequence}`. Each summary contains `id`,
`sequence`, `businessDate`, `currency`, and `createdAt`. It omits source rows,
results, counts, fingerprints and idempotency keys. Filtering and ordering occur
in SQL before fetching at most `limit + 1` headers.

If another row is visible, `nextBeforeSequence` is the last returned sequence.
Pass it as `beforeSequence` with the **same filters** to continue toward older
allocations. Null means no further matching row was visible at this read, including
an exactly full final page; no matches returns `{ "batches": [], "nextBeforeSequence": null }`.
Keep 64-bit cursor values exact when decoding JSON; do not round them through a
JavaScript `Number` beyond its safe integer range. A cursor is not an authorization token.

Sequence order is allocation order, not business-date, timestamp or commit order.
Equal creation timestamps, UUID collation and rolled-back sequence gaps do not affect
page boundaries. Newly allocated batches appear when refreshing the first page.
Pages are live reads: a transaction can allocate an ID and commit after a client has
already passed that position. Refresh from the first page to discover it; this endpoint
is a browsing API, not a complete synchronization feed or frozen snapshot.

Invalid parameters return HTTP 400 with problem details. Empty `limit` uses 50;
empty `beforeSequence` or `businessDate` is treated as omitted. An empty currency
is invalid. No-match filters return 200, not 404.

Flyway migration V2 assigns sequences to existing batches while retaining their IDs
and evidence. Their assigned order is unspecified and does not reconstruct historical
creation order. Back up a retained database before upgrading; this schema migration
is not an online/no-lock migration guarantee.

V3 adds a currency/sequence index for currency-only browsing; the response and
cursor contract are unchanged. Retained databases need the same backup and migration
planning as other schema upgrades. PostgreSQL batch-list statements also avoid named
server preparation so a previous skewed filter does not pin later pages to one generic
plan. Parameters remain bound; this implementation detail does not alter the HTTP or
cursor contract. See the [measured query history](mixed-prepared-plans.md).

## Record a review transition

```bash
curl -i -X POST http://127.0.0.1:8081/api/results/RESULT_ID/reviews \
  -H 'Content-Type: application/json' \
  -d '{"targetState":"IN_REVIEW","expectedVersion":0,"actor":"demo-reviewer","note":"Checking the synthetic source file."}'
```

Replace `RESULT_ID` with an exception result's ID. A successful transition returns
200 and the updated result with an incremented version. Send `targetState` as an
exact state name, such as `"IN_REVIEW"`. Numeric positions (even quoted) and padded
names return 400. The note and any non-null actor must be JSON strings.
A valid transition and a
current `expectedVersion` are both required. Notes are mandatory for every transition
(1–500 characters after the nonblank check). In the default demo, actor is a
self-reported nonblank label up to 80 characters. In `secured` mode, omit actor
(or send null); a supplied non-null actor returns 400 and the verified token subject
is stored instead. Leading and trailing whitespace is stripped before storage. Resolving
requires `IN_REVIEW` first. See [the state table](design.md).

Send `expectedVersion` as an unquoted JSON integer from 0 through 2147483647.
For example, `1` is valid; `1.0`, `1e0`, `1.9`, and `"1"` return 400 before
the review transaction. Clients that used a string or floating-point serializer
must send the integer returned by the result endpoint. This field-specific rule
does not change decimal amount input.

A stale version or disallowed transition returns 409. Fetch the latest result and
review the intervening changes; do not blindly overwrite with an incremented number.
Unlike batch creation, review submissions do not have idempotency keys. After an
ambiguous network failure, fetch the result and events to determine whether the
transition committed before deciding to submit another transition.

## Read audit history

`GET /api/results/{id}/events?limit=50&afterSequence=0` returns one page, or 404 for
an unknown result. Each event includes sequence, result ID, actor, actorSource,
nullable actorIssuer, from/to state, resulting version, note and UTC timestamp.
See [reviewer provenance](reviewer-provenance.md) for the three identity-source
values and retained-data behavior. Matched results cannot be reviewed and return
an empty page.

| Parameter | Contract |
| --- | --- |
| `limit` | Default 50; integer from 1 to 200 |
| `afterSequence` | Default 0; nonnegative signed 64-bit integer; exclusive lower bound |

Invalid values return HTTP 400 with `application/problem+json`. Omitted or empty
parameters use their defaults. Sequences are database-wide integers, so gaps are
normal. Use the returned value; do not calculate it from a page number or row count.

The response is an object with `events` and `nextAfterSequence`:

```json
{
  "events": [{
    "sequence": 12,
    "resultId": "RESULT_ID",
    "actor": "demo-reviewer",
    "actorSource": "DEMO_LABEL",
    "actorIssuer": null,
    "fromState": "OPEN",
    "toState": "IN_REVIEW",
    "resultingVersion": 1,
    "note": "Checking the synthetic source file.",
    "createdAt": "2026-10-04T12:00:00Z"
  }],
  "nextAfterSequence": 12
}
```

This illustrative `limit=1` response indicates that another event was visible.
Request the same result ID with `afterSequence=12` to continue. Events are ordered
by sequence ascending; the cursor identifies the **last returned** event, not the
extra event fetched to detect another page. A final page has `nextAfterSequence: null`,
even when it contains exactly `limit` events. An empty page is
`{"events":[],"nextAfterSequence":null}`.

Each request reads committed history; the page sequence is not a frozen snapshot.
New reviews can appear on later pages. A null cursor means there were no further
visible events at that read, not that the result can never receive another review.
To poll again, retain the last event sequence (or 0 if none) and use it as
`afterSequence`. Cursors must be kept with their result ID and retained database;
they are not global change-stream positions or authorization tokens.

**Migration from the initial prototype:** this endpoint previously returned a bare
array containing all events. Callers must now read `response.events` and follow
`nextAfterSequence` until null. The demo and restart scripts use the new contract.

## Health

`GET /actuator/health` reports `{"status":"UP"}` when healthy. Internal component
details and other actuator endpoints are not exposed by the default configuration.

Business dates use [typed JDBC calendar values](business-dates.md) for reads and
filters, preserving the date across JVM timezone changes without converting it
through a legacy date/time representation.

Business-date creation and exact-date filters accept `0001-01-01` through `9999-12-31` inclusive; other years return 400. See [the range and retained-data compatibility contract](business-dates.md#supported-input-range).
