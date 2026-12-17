# Next work

The project is intentionally a small backend service. PostgreSQL verification was
completed on October 3, 2026: the shared API suite and packaged-app restart checks
pass on both engines. That work also found and fixed locale-dependent response
ordering. See [the evidence](verification.md).

Remaining priorities are planned work, not claims of completed features.

[Reviewer provenance](reviewer-provenance.md) now records the identity source and
verified issuer on new audit events. Earlier rows remain unknown; this does not
replace issuer membership verification or tamper-resistant audit storage.

1. Verify external issuer membership and revocation. The optional
   [startup-loaded subject/tenant membership file](tenant-memberships.md) now adds an
   exact local allowlist and real-JWT HTTP coverage, but it is static configuration,
   requires restart and does not verify provider login, groups or revocation.
   The opt-in [JWKS trust mode](jwks-rotation.md) now exercises unknown-key refresh
   against a synthetic loopback issuer; external provider login, discovery, TLS/DNS,
   cache expiry and user revocation remain unverified. The [JWKS transport](jwks-transport.md)
   now checks bounded bodies, no-follow redirects and a [complete-fetch deadline](jwks-deadline.md),
   including trickling headers/body, interruption and recovery. Concurrent refresh
   pressure and external provider integration remain separate work. The
   [packaged HTTPS rehearsal](jwks-https-package.md) checks local CA trust and host
   validation using the real JVM; it does not verify an external provider. [Decoder admission](jwt-admission.md)
   bounds simultaneous decoding/cache-lock waiters, not their duration or fairness.
   Immediate endpoint failure, cached-key continuity, malformed/empty-set rejection
   and recovery now have real-decoder checks; failures return sanitized 503 responses.
   Define tenant administration, export/deletion and operational separation before
   real multi-tenant deployment.
2. Add fair scheduling and edge controls beyond the optional
   [process and tenant API rate budgets](rate-limits.md); define retention and operational
   backup/recovery policy.
   The [logical restore rehearsal](backup-restore.md) checks a quiesced synthetic
   PostgreSQL checkpoint; off-host retention, real recovery objectives and H2 backup
   remain unverified. [Request diagnostics](request-diagnostics.md) now correlate
   responses and route-template completion events without logging input values;
   log transport, retention, integrity and distributed tracing remain deployment work.
   API responses now share a [no-store policy](response-caching.md); client/device
   storage controls and transport security remain deployment responsibilities. An
   opt-in [request upload-inactivity timeout](upload-timeouts.md) now bounds a stalled
   Tomcat body read; total upload deadlines, proxy behavior and distributed controls
   remain open.
3. Verify manual assistive-technology behavior, physical devices and external issuer login for the
   [review workspace](secured-review-interface.md). The opt-in secured screen accepts
   existing tokens; it does not implement provider login. Keep source corrections
   separate from review notes.

The [secured profile](authentication.md) now derives reviewer identity from verified
JWTs and enforces separate read/create/review scopes. [Tenant ownership](tenants.md)
now scopes data and idempotency to a signed tenant claim, with existing rows retained
in demo. External issuer membership configuration remains unverified.

The JSON write endpoints now enforce a 512 KiB body limit before parsing, with
fixed-length and chunked HTTP cases. See [request bounds](request-bounds.md) for
the scope; aggregate concurrency is covered separately and the optional
[upload-inactivity timeout](upload-timeouts.md) closes stalled reads. It is not a
total upload deadline. The optional process budget does not bound work across
replicas. The [concurrent API cap](concurrency-limits.md)
now bounds admitted synchronous handler lifetimes in one process, not servlet
queues, all memory or work across replicas. Its optional per-tenant ceiling prevents
one tenant from occupying the global allowance when configured lower; fair scheduling,
the optional tenant rate budget limits a single tenant's burst but does not reserve
capacity or fairly schedule refill. Edge enforcement remains separate work.

The [mixed-history experiment](mixed-prepared-plans.md) now supports a query-scoped
PostgreSQL mitigation for currency browsing. Bound parameters are retained and no
pooled-session setting changes. Re-evaluate the policy with representative allocation
distributions and concurrent traffic; current sequential fixtures do not make it a
general performance guarantee.

Before adding fuzzy matching or ML, define a labeled synthetic evaluation set with
held-out ambiguous cases and a deterministic baseline. Suggested pairs must retain
their evidence and require review. Do not use a model score as a reason to hide a
duplicate-reference exception.

Audit pagination now limits rows in SQL, with an exclusive sequence cursor, a
200-event maximum and documented live-read semantics. Contract tests cover page
boundaries, later reviews, equal timestamps, rollback gaps and reads during an
uncommitted review; the demo resumes a cursor after application restart.

The [secured executable-JAR check](secured-package-checks.md) now covers profile
startup, file-based trust configuration, retained tenant state and manual pinned-key
replacement on restart. The embedded HTTP JWKS fixture separately covers a live
unknown-key refresh. External membership and user revocation remain separate work;
neither test signer substitutes for an identity provider.

[Tenant-filtered characterization](tenant-query-characterization.md) now covers
uneven ownership and first/continuation pages. A tenant/currency index alone failed
to fix the large-tenant PostgreSQL scan and was rejected. Before another query/schema
change, compare joint-selectivity statistics and allocation orders; preserve this
baseline and measure planning/write/storage costs as appropriate.

The [joint-statistics experiment](tenant-statistics.md) now compares index/MCV/both
across blocked and shuffled allocations. Only the combination changed the large
rare-currency scan; the common-currency blocked scan remained. Verify the candidate
on ordinary tables with repeated trials and maintenance/write-cost checks before
promoting it. The [ordinary-table follow-up](ordinary-table-statistics.md) now defines
fresh logged clones, three/200-tenant fixtures, four counterbalanced configurations,
shared-buffer plans and incremental insert/ANALYZE observations. It remains a
single-connection experiment, not concurrent production evidence. No new index or
statistics migration has been released.

An opt-in [explicit JWKS cache age](jwks-cache-expiry.md) now has controlled-clock
decoder checks and a real-TTL packaged HTTPS workflow. Default caching remains
unchanged; external issuer revocation and concurrent refresh fairness remain open.

The [three-engine browser matrix](browser-engines.md) extends existing demo and
secured workflows to Chromium, Firefox and WebKit at two desktop-context widths.
This does not substitute for the remaining device/assistive-technology checks.

- [Duplicate JSON object fields](json-input.md) are rejected before reconciliation/review dispatch; business-reference handling and exact-decimal validation remain separate.

The [enabled packaged budget rehearsal](rate-limits.md#enabled-executable-jar-rehearsal)
now checks tenant bursts, security precedence, rejected writes and restart reset on
both database profiles. Fair scheduling, edge upload controls and external issuer
membership remain open.

[Review text validation](review-text.md) rejects NUL and malformed surrogate
sequences before writes while preserving valid Unicode. Verified subjects and
configured issuers now share that text boundary; external issuer membership and
retained-data policy remain separate concerns.

The optional [JWKS fetch interval](jwks-fetch-interval.md) bounds sequential issuer
request attempts per decoder. It defaults off and trades rotation/outage availability
for fewer outbound attempts; it does not provide fairness or user revocation.
