# Configured tenant memberships

The secured profile normally trusts the configured issuer to place an authorized
`tenant_id` in each signed token. An optional startup-loaded membership file adds a
local boundary between the verified `sub` and that tenant claim.

```json
{
  "version": 1,
  "memberships": [
    {"subject": "reviewer-123", "tenants": ["acme-ledger"]},
    {"subject": "operator-456", "tenants": ["acme-ledger", "northwind"]}
  ]
}
```

Start the secured profile with an absolute file URI:

```bash
--recon.security.membership-file=file:/absolute/path/tenant-memberships.json
```

Omitting the property preserves the existing signed-tenant behavior. An explicitly
empty or whitespace-only value fails startup. When supplied, the file must be a
regular non-symlink file of at most 65,536 bytes, enforced by a bounded read of
at most 65,537 bytes. Version must be
the JSON integer `1`; there must be 1–10,000 unique subjects, each with a nonempty
set of unique tenant IDs. Subjects and tenants use the same validation contracts as
accepted JWTs. Unknown fields, duplicate JSON fields, duplicate subjects, duplicate
tenants, trailing JSON values, reserved `demo`, malformed text and unreadable files
prevent startup. The strict parser is independent of HTTP mapper settings. Keep
the operator-owned file stable while startup reads it; the file is not an
authenticated or atomically updated trust store.

The file is read once. A valid token whose exact subject/tenant pair is absent gets
403 before repository access. Request headers and bodies cannot override the pair,
and the rejection body does not echo either identifier. Authentication failures
remain 401 and scope failures remain 403 at the Spring Security boundary.

This is static operator configuration, not an identity-provider integration. Updates
require an application restart; there is no directory lookup, group expansion,
administration API, change audit, revocation feed or coordinated multi-replica reload.
The configured issuer still defines the subject namespace. Operators must protect,
review and distribute the file alongside other trust configuration. A stolen token
for a listed pair remains usable until the existing token/key controls reject it.

`TenantMembershipHttpTest` starts embedded Tomcat with a real RSA decoder and JDBC.
It proves a listed pair can read/write, two unlisted combinations receive 403, a
forged tenant header is ignored and rejected writes do not reserve idempotency keys.
The fixture is synthetic and does not verify an external identity provider.

The packaged `scripts/secured_smoke.py` also checks blank configuration at startup,
then changes the membership file while the process is running. The old mapping
remains in effect until a restart. After restart, the same unexpired token is denied
for the removed tenant; a separately listed replacement subject can inspect the
unchanged review, audit and idempotent replay. A rejected create leaves its key
available. The same subject still has access to its retained tenant. These are
local H2/PostgreSQL fixture checks, not an automatic revocation service.
