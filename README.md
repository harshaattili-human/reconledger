# ReconLedger

Two bank-feed rows say **$20.00** each. The ledger has one **$40.00** row with the same reference. The totals balance. Would you close the exception?

ReconLedger leaves it open. The rows might represent a legitimate split or a duplicate import; the amounts alone can't tell you which. This Java 17 / Spring Boot service reconciles two feeds, keeps the original records, and lets a reviewer document a decision without rewriting the evidence.

[Inspect the six-reference batch](examples/mixed-batch.json) · [See a competing review](docs/images/stale-review.png) · [Run the demo](#run-the-demo)

## Follow two references through the same import

| Reference | Left feed | Right feed | What the system records |
| --- | --- | --- | --- |
| `INV-104` | `bank-004` 20.00 and `bank-005` 20.00 | `ledger-004` 40.00 | `DUPLICATE_REFERENCE`. All three records stay visible. |
| `INV-101` | `bank-002` 80.00 | `ledger-002` 85.00 | `AMOUNT_MISMATCH`. Resolving the review leaves the $5.00 difference intact. |

The [matching rule](src/main/java/dev/harshaattili/reconledger/ReconciliationEngine.java) checks multiplicity before comparing amounts. There's no tolerance, rounding to hide a difference, or guessed pairing. The [runnable walkthrough](scripts/demo.py) creates this batch, replays it, reviews the mismatch and reads it back. It compares every source ID, reference, side and decimal amount against the input after review. Matching totals or unchanged result counts alone wouldn't catch a swapped row.

<details>
<summary>See what the second reviewer sees after a conflicting save</summary>

![ReconLedger shows the original 80.00 and 85.00, keeps the second reviewer's draft, and requires an explicit reload before another save.](docs/images/stale-review.png)

A [desktop browser test](https://github.com/harshaattili-human/reconledger/actions/runs/47845450526) captured this screen using a synthetic batch in the local demo profile. The second browser is still displaying the version it read; it must reload to see the committed decision.

</details>

## Run the demo

From the repository root with Java 17 and Python 3 (the Maven wrapper downloads dependencies on first use):

```sh
./mvnw package -DskipTests
java -jar target/reconledger-0.1.0-SNAPSHOT-app.jar
```

In a second terminal, run `python3 scripts/demo.py`, then open the [local review workspace](http://127.0.0.1:8081/review/index.html). Select the batch for `2026-10-03` / `USD` and inspect `INV-101`: the review is resolved, the outcome is still a mismatch, and both source amounts remain. Each demo invocation writes a new synthetic batch. H2 retains it under `.local/` across restarts from the same directory. On Windows, use `mvnw.cmd`.

Run `./mvnw verify` for the test suite; [PostgreSQL setup](docs/postgresql.md) runs the same contract against a second database engine. The default demo binds to loopback and reviewer names are self-reported. The separate [secured profile](docs/authentication.md) uses signed reviewer and tenant claims.

## What happens when the happy path breaks?

| Failure | Design choice | Where to check it |
| --- | --- | --- |
| The client loses the response to an import and retries. | A tenant-scoped unique key and a fingerprint of normalized input distinguish an equivalent replay (200) from a changed payload (409). | [Input normalization](src/main/java/dev/harshaattili/reconledger/BatchNormalizer.java) · [API contract](docs/api.md#create-or-replay-a-batch) |
| Two reviewers submit against the same version, or an audit write fails. | A version-checked update and the event insert share a transaction. A stale decision cannot overwrite the winner; failed audit insertion rolls back the transition. | [Concurrent review and rollback tests](src/test/java/dev/harshaattili/reconledger/ReconciliationApiTest.java) |
| A backup predates a committed import. | The restored database cannot remember a key created after the backup. The restore rehearsal exercises retries on both sides of that boundary. | [PostgreSQL restore experiment](docs/backup-restore.md) |

[Design notes](docs/design.md) · [Verification record](docs/verification.md) · [Rejected index experiment](docs/tenant-query-characterization.md) · [API and limits](docs/api.md) · [Roadmap](docs/roadmap.md)

Harsha Attili's independent portfolio project, developed with AI assistance and synthetic records. This local prototype does not move money. It uses two decimal places and one currency label per batch; it does not implement FX, settlement or currency-specific minor units.

**Companion project:** [RunbookOps](https://github.com/harshaattili-human/runbookops) asks a similar question of an AI system: can you trace a suggested investigation back to the passage that actually supports it?
