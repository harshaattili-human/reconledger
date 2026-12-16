# ReconLedger

[![Java verification](https://github.com/harshaattili-human/reconledger/actions/workflows/ci.yml/badge.svg)](https://github.com/harshaattili-human/reconledger/actions/workflows/ci.yml)

ReconLedger is a Java 17 and Spring Boot service for reconciling two transaction feeds. It preserves the submitted records, classifies exact and ambiguous outcomes, and records reviewer decisions without rewriting the source evidence.

![ReconLedger review workspace after a competing reviewer saved a newer version.](docs/images/stale-review.png)

## What it does

- Normalizes amounts to two decimal places without rounding fractional cents.
- Checks duplicate references before comparing totals or pairing records.
- Stores batches, source records, results, review state, and audit events with JDBC and Flyway.
- Uses tenant-scoped idempotency keys to distinguish an equivalent retry from changed content.
- Rejects stale review updates with an optimistic version check.
- Supports H2 for the local demo and PostgreSQL 16 for the second tested database profile.
- Provides an opt-in secured profile with JWT validation, scopes, and tenant ownership.

The service does not move money, settle transactions, or modify the submitted source records.

## Run the demo

From the repository root with Java 17 and Python 3:

```sh
./mvnw package -DskipTests
java -jar target/reconledger-0.1.0-SNAPSHOT-app.jar
```

In another terminal:

```sh
python3 scripts/demo.py
```

Open <http://127.0.0.1:8081/review/index.html>. Select the batch for `2026-10-03` and `USD`, then inspect `INV-101`. The review is resolved while the original `80.00` and `85.00` amounts remain unchanged.

The walkthrough uses [a seeded synthetic batch](examples/mixed-batch.json), submits it twice to exercise idempotency, records one review, and reads the evidence back. Each run creates a new batch. H2 stores local data under `.local/` when the application is started from the repository root.

## Architecture

| Part | Implementation |
| --- | --- |
| Matching | [Deterministic reconciliation engine](src/main/java/dev/harshaattili/reconledger/ReconciliationEngine.java) using exact references and `BigDecimal` |
| Persistence | Spring JDBC repositories and Flyway migrations for H2 and PostgreSQL |
| Idempotency | Canonical input fingerprint plus a tenant-scoped database uniqueness constraint |
| Review | Version-checked state transition and audit insertion in one transaction |
| Security | Optional Spring Security resource-server profile with verified reviewer and tenant claims |
| Interface | Packaged review workspace with explicit reload after conflicts or ambiguous saves |

## Tests

Run the main suite with:

```sh
./mvnw verify
```

The same API contract runs against H2 and PostgreSQL in CI. Separate workflows exercise the packaged application, secured profile, pinned-key and JWKS behavior, retained-data upgrades, browser interactions, dependency audits, and PostgreSQL restore rehearsal. See [CONTRIBUTING.md](CONTRIBUTING.md) for the commands and [the verification record](docs/verification.md) for observed environments and limits.

## Known limitations

- Each batch has one currency label and two-decimal amounts. FX, settlement, and currency-specific minor units are outside the service.
- The default demo uses self-reported reviewer labels. The secured profile verifies JWTs but has no external provider login or membership service.
- Rate, concurrency, and stalled-upload controls are optional and process-local; they do not provide fair or distributed scheduling.
- The PostgreSQL backup check is a quiesced logical-restore rehearsal, not a recovery-time or recovery-point guarantee.
- Query experiments use authored synthetic distributions and do not establish production latency or throughput.
- Browser automation does not replace physical-device or manual assistive-technology testing.

See [known issues](docs/known-issues.md) for current operational gaps and [the roadmap](docs/roadmap.md) for planned work.

## Project notes

[Design decisions](docs/design.md) · [API contract](docs/api.md) · [Authentication](docs/authentication.md) · [Review interface](docs/review-interface.md) · [Companion project: RunbookOps](https://github.com/harshaattili-human/runbookops)

Independent portfolio project by Harsha Attili, developed with AI assistance. All transaction records and performance fixtures are synthetic.
