# Operations runbook

Status: first-slice procedures; **production contacts, deployed monitoring and
restore execution are pending**. Local commands are in [root README](../../README.md).

## Triage
Capture time, operation, HTTP status/errorCode and safe correlation ID.
Do not collect passwords, cookies, CSRF tokens, full emails or vault names.
Determine whether the failure affects one owner, all auth, all vault reads or
database connectivity. No health endpoint is asserted here.

| Symptom | Investigate | Safe action / verification |
| --- | --- | --- |
| Backend cannot start | Required env, DB reachability, Flyway history, production secure settings | Correct configuration through secret management; preserve migration evidence; do not disable checks |
| DB timeout / unavailable | Pool saturation, DB locks, statement/socket timeout, disk and connections | Reduce incoming load/stop rollout; preserve data; recover DB then verify owner reads and session behavior |
| CSRF rejection | Missing bootstrap, token stale after login/logout, cookie origin | Refetch token on explicit retry; never disable CSRF |
| 401 after activity | Idle/absolute age, server clock, DB session expiry | Reauthenticate; activity cannot extend 8-hour absolute lifetime |
| 429 / users share one IP | Shared throttle, actual remote address, proxy topology | Investigate abuse and NAT/proxy concentration; do not trust arbitrary forwarded headers |
| Create response lost | Original UUID key and payload; owner's list | Explicit retry with original identity only; never issue a new key automatically |
| 409 on create replay | Same key reused for different payload | Explain conflict; a genuinely new operation needs a new key, not a background retry |
| Unexpected 404 | Authenticated owner and requested ID | Foreign and missing intentionally look identical; do not reveal existence |
| Session/throttle table growth | Cleanup scheduler, expiry indexes, bounded batch behavior | Escalate before storage exhaustion; never purge active sessions or vault replay records ad hoc |

## Suspected account/session compromise
Restrict exposure through approved incident controls; preserve redacted evidence.
Revoke affected sessions through a reviewed operator procedure (no admin API is
claimed). Rotate exposed secrets with a coordinated rollout; a throttle-secret
change can affect IP identity consistency. There is no email verification,
password-reset or MFA recovery workflow in this slice.

## Backup/restore
Use an approved PostgreSQL backup/PITR process, encryption and restricted access.
Restore into an isolated environment first; verify migration version, account
uniqueness, owner isolation, vault cap/replay constraints and session invalidation
policy. Coordinate cutover to avoid split-brain writes. Record RPO/RTO observed;
none are promised yet. Do not overwrite live state merely to test a backup.

## Recovery completion
Confirm representative register/login/logout/owner-read/create-replay checks with
synthetic accounts, within throttle limits. Verify no disabled future control was
enabled and no sensitive information entered logs. Incident owner signs off.
