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

Omitting the property preserves the existing signed-tenant behavior. When supplied,
the file must be a regular non-symlink file of at most 65,536 bytes. Version must be
the JSON integer `1`; there must be 1–10,000 unique subjects, each with a nonempty
set of unique tenant IDs. Subjects and tenants use the same validation contracts as
accepted JWTs. Unknown fields, duplicate JSON fields, duplicate subjects, duplicate
tenants, reserved `demo`, malformed text and unreadable files prevent startup.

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
