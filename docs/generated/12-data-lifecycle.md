# Data lifecycle

| Data | Creation/use | Expiry/deletion position |
| --- | --- | --- |
| Account/email/hash | Registration; credential verification | No delete/reset API in first slice; production retention/deletion process unresolved |
| Vault metadata | Owner create; owner list/get | No update/delete in slice |
| Owner idempotency identity | Stored as `vaults.creation_key` with unique owner-key | Permanent lifetime replay; do not add time-based pruning |
| Session/attributes | Session establishment, activity and authentication | 30 min idle, 8 h absolute, logout invalidation required; physical cleanup must be separately verified |
| Throttle | Shared per-operation IP-derived subject and window | Expiry field/index and bounded cleanup observed; execution evidence pending |
| Logs/backups | Operational processing and recovery | Retention, access, encryption and deletion propagation require owner approval |

## Observed persistence
Flyway V1 creates `accounts`, `vaults`, `auth_throttle`, `spring_session`,
`spring_session_attributes`. The vault owner foreign key has no cascading account
delete clause. Session attributes cascade when their session row is removed.
Account creation timestamps are **not present in the observed schema**.

`auth_throttle.subject_hash` stores a 64-character value rather than a raw-IP
column. Observed `Throttle` computes HMAC-SHA256 with `DLS_THROTTLE_SECRET`;
the secret must be stable across instances/restarts. This is pseudonymous, not
automatically anonymous. No content objects, recipient keys or billing data exist
in this migration.

## Lifecycle controls
Expiry of access and physical row cleanup are distinct. Standard Spring Session
cleanup is disabled in observed configuration; observed `Retention.cleanup`
replaces it with a 60-second fixed delay and at most 1,000 expired rows per table
per tick. Execution and operating adequacy still need proof.
Backups can retain expired/deleted state; restored
sessions need an explicit invalidation policy before cutover.

Future account deletion must resolve replay lifetime, foreign keys, privacy
retention and backups in a new approved design—not ad hoc SQL deletion.
