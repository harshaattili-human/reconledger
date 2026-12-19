# Reject ambiguous JSON object fields

Reconciliation writes now reject duplicate object field names with the existing
400 malformed-request response. The Jackson streaming parser checks names within
each object before controller dispatch, including nested source records and names
that are equivalent after JSON escape decoding. Identical repeated values are also
rejected: clients must send one value, rather than rely on parser-specific ordering.
A repeated name in separate objects remains valid, as do repeated words in strings.

The policy applies to Boot's application JSON mapper in both demo and secured
profiles. It preserves auto-configured modules, exact-decimal validation, unknown
field rejection and the existing 512 KiB body bound. Security still precedes parsing;
an unauthenticated request receives 401 and a missing write scope receives 403.
Authorized malformed writes receive 400 before reserving an idempotency key or
changing review version/audit. Errors return a fixed message, not parser diagnostics
or the submitted values. Nimbus token/JWKS parsing is separate and unchanged.

This is an intentional tightening of the input contract. A caller that previously
sent repeated fields must correct its JSON. It does not canonicalize Unicode field
names, normalize values or change the rule for duplicate business references in
arrays. Field tracking adds parser work within the existing byte bound; no parsing
throughput or aggregate-memory guarantee is claimed. A custom replacement mapper
must preserve this policy explicitly.

## Reproduce

```sh
./mvnw verify
python3 scripts/smoke.py --database h2
# Follow docs/postgresql.md for a disposable PostgreSQL environment.
python3 scripts/smoke.py --database postgres
```

Three added JUnit cases cover default-demo MockMvc plus secured real HTTP with the
actual decoder and database. Batch variants include conflicting/identical root
currency, nested amount, null overwritten by a value, escaped equivalent amount
names and repeated arrays. Review variants include version, state, note and actor
overwritten by null. Rejection must leave keys unused and review/audit unchanged;
subsequent unique-field requests succeed with verified reviewer attribution.
The packaged check exercises fixed/chunked duplicate root/nested writes against the
actual JAR, verifies unused keys and unchanged version/audit after a rejected review.
Existing fixtures with field names repeated across separate records remain valid.

## Baseline and execution

Test-only commit `849fdc8a740a463ce58f1cf9bc251c4083d6ce3f` exposed the current
behavior in [run 40706869507](https://github.com/harshaattili-human/reconledger/actions/runs/40706869507).
H2 job `122881240054` and PostgreSQL job `122881240556` failed the three new assertions: demo and secured batch
creation returned 201, and the secured review returned 200, where 400 was required.
Each loop stopped at its first failure; this does not establish every variant's
baseline behavior. The remaining 119 cases passed on each engine. Local whitespace and smoke-script
compilation passed; the
Boot parent is not cached locally, so full Java/database execution uses hosted CI.

Implementation follows the [Boot mapper customization extension](https://docs.spring.io/spring-boot/4.0/api/java/org/springframework/boot/jackson/autoconfigure/JsonMapperBuilderCustomizer.html)
and Jackson's `StreamReadFeature.STRICT_DUPLICATE_DETECTION` contract. No schema,
identity policy, migration or dependency changes are required.

Optional interview exercise: why can accepting the last duplicate value produce
different interpretations between a validator, signature layer and business parser?


Implementation `45ade85cf1c1a62112625804b9c2e6e36362c70b` passed all five jobs in
[run 40707446705](https://github.com/harshaattili-human/reconledger/actions/runs/40707446705).
H2 `122883259496` and PostgreSQL `122883259463` each passed the same 122 Java
cases with zero failures, errors or skips, including all variants in the three new
cases. These are 122 cases on two engines, not 244 distinct cases. Both default
packaged checks passed the new fixed/chunked duplicate-field workflow and matched
21 response IDs to redacted completion events across restart. Existing secured
packages, pinned-key and HTTPS JWKS checks, retained Boot 3 upgrade and PostgreSQL
restore `122883260010` also passed.

Browser `122883259307` passed the existing 36 demo, 24 secured and ten repeated
Chromium access-rejection executions (70 executions, not 70 independent workflows).
Audit `122883259742` inventoried 73 packaged Java libraries with zero advisory
entries in the dated snapshot; this does not establish vulnerability freedom.
Java 17.0.21, Boot 4.0.8, H2 2.3.232 and PostgreSQL 16.15 ran on Ubuntu 24.04.
No dependency, schema, identity or query-plan change was needed. Final-head checks
are linked from [PR 36](https://github.com/harshaattili-human/reconledger/pull/36).

## Review version tokens

The optimistic comparison answers “is this the result version the caller read?”
Truncating a fractional value changes that question. Against the prior application,
a synthetic MockMvc/H2 request sent `0.9` to an open result at version 0 and
received 200 instead of 400. The test stopped on that first baseline failure.
The fix checks the JSON token on the review field before conversion. Other
integer fields, query parameters and the intentionally flexible decimal amount
format do not use the new deserializer. No migration or stored row changes.

The default-profile regression exercises malformed or out-of-range values,
a valid but stale integer (409) and a valid current integer (200). A secured
embedded-HTTP case first commits version 1, rejects fractional, quoted and
exponent forms, compares the complete event page before/after rejection, then
resolves the result once with integer 1. A rejected write cannot itself become a
review event. The browser already sends the numeric version from the detail response.

Reproduce the focused checks on the [configured test database](postgresql.md):

```sh
./mvnw '-Dtest=ReconciliationApiTest#reviewVersionMustBeAnExactJsonIntegerBeforeOptimisticComparison,AuthenticatedApiTest#fractionalReviewVersionCannotResolveAnInReviewResult' test
```

Both focused cases passed locally on H2 using Java 21 with source/target 17;
the local runtime lacked the JDK signature archive for `--release 17`. See the
pull request for the standard Java 17 build on both databases.

## Source IDs and references

The [baseline regression](https://github.com/harshaattili-human/reconledger/actions/runs/47532289004)
sent a numeric left reference `42` opposite a textual right reference `"42"` with
equal amounts. On PostgreSQL the original endpoint returned 201 and recorded
`MATCHED` / `NOT_REQUIRED`. The persisted evidence could no longer distinguish
the two input types. Validation of an already converted Java string was too late.

The mapper now requires a JSON string on `LedgerRecord.recordId` and
`LedgerRecord.reference` before conversion. Existing validation still checks
null, length and permitted characters. A valid textual `"042"` remains distinct
from `"42"`; numeric-looking text is allowed. The test covers both sides, rejection
before key reservation, rejection even when coercion could produce an existing key's
payload, and successful replay of the valid batch. Decimal amounts retain their
numeric/quoted input formats. There is no schema change and no reconstruction of
the original JSON types for historical batches.

## Review states and audit text

On a local H2 demo, posting either `2` or `"2"` for `targetState` moved an
open synthetic result to `IN_REVIEW`, the enum at position 2. Separate reviews
with `actor: 7` or `note: false` wrote the strings `"7"` or `"false"` to the
audit. All of those requests advanced the version.

The API now takes exact state names. Review notes and non-null actors use the
same JSON string check as source IDs. Quoted text like `"7"` is still valid.
In secured mode the actor still comes from the token; omit the field or send
null. Invalid types return 400 before the review transaction. Existing audit
rows cannot tell us which original JSON types were sent.

The demo case checks rejection, then a successful transition with quoted text.
The secured HTTP case checks a result already in review: an invalid resolution
leaves the event page unchanged and the original version still works.

```sh
./mvnw '-Dtest=ReconciliationApiTest#reviewRequiresNamedStateAndTextBeforeRecordingAnEvent,AuthenticatedApiTest#resolvingRequiresAStateNameAndTextualNote' test
```
