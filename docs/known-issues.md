# Known issues

This page lists current product and operational gaps. Detailed experiment records remain in the linked documents.

## The service is not a payment or settlement system

ReconLedger compares records and stores review decisions. It does not transfer funds, post accounting entries, settle transactions, or correct source data. A batch has one currency label and two-decimal amounts; FX and currency-specific minor units are not implemented.

## External identity and membership are not integrated

The secured profile validates configured JWT issuers, audiences, scopes, subjects, and tenant claims. Synthetic local issuers exercise pinned keys and JWKS behavior. There is no provider login, discovery flow, user revocation, tenant administration, or runtime membership service. See [authentication](authentication.md) and [tenant ownership](tenants.md).

## Admission controls are process-local

Optional rate and concurrency limits protect one application process. An optional Tomcat [upload-inactivity timeout](upload-timeouts.md) closes stalled body reads. These controls do not reserve capacity, fairly order tenants, impose a total upload deadline, cover every servlet or network buffer, or coordinate replicas. Edge limits and distributed quotas remain deployment responsibilities. See [rate limits](rate-limits.md) and [concurrency limits](concurrency-limits.md).

## Backup evidence has a narrow scope

The PostgreSQL workflow restores a quiesced synthetic logical backup into a fresh database and checks retained rows, sequences, idempotency, tenant access, and later writes. It does not establish crash recovery, point-in-time recovery, off-host retention, key recovery, or recovery objectives. See [backup and restore](backup-restore.md).

## No query-index candidate is ready to release

Tenant-filter experiments use authored distributions and single-connection measurements. A tenant and currency index alone failed to fix the observed PostgreSQL scan. Joint statistics helped rare cases but left common cases unresolved. No migration was promoted. See [tenant query characterization](tenant-query-characterization.md) and [joint statistics](tenant-statistics.md).

## Audit retention and tamper resistance are undefined

Review events are transactionally consistent and retain identity provenance for new secured events. The project does not define long-term retention, external archival, tamper-resistant verification, or recovery of missing issuer provenance for legacy rows. See [reviewer provenance](reviewer-provenance.md).

## Browser and device coverage is incomplete

Automated Chromium, Firefox, and WebKit workflows cover review conflicts, ambiguous saves, pagination, and secured access at two widths. Physical devices, external identity-provider login, and manual assistive-technology testing remain open. See [browser coverage](browser-engines.md).
