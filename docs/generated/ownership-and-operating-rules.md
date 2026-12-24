# Ownership and operating rules

| Responsibility | Implementation owner | Production accountable owner |
| --- | --- | --- |
| Backend, OpenAPI, migrations, backend tests | Backend contributor | Unassigned |
| Frontend and browser behavior | Frontend contributor | Unassigned |
| Compose, setup scripts, CI and integration | Integration owner | Unassigned |
| Documentation/evidence | Documentation maintainer, reviewed by integration owner | Service owner must approve |
| Security incidents, database restore, privacy requests | Requires named operator/security/privacy roles | Unassigned; release blocker |

Do not invent team names, contact addresses or on-call rotations.

## Operating rules
1. Never expose another owner's metadata, bypass authentication, or disable
   CSRF/throttling to recover availability.
2. Never enable future legacy features without separate design and verification.
3. Keep secrets in the process environment/approved secret store; no logs,
   source, screenshots or incident attachments containing session credentials.
4. Treat uncertain writes as uncertain. Preserve the original idempotency key;
   investigate before issuing a fresh create.
5. Use non-destructive recovery. Database snapshots/backups and migration
   compatibility must be checked before deploying an older binary.
6. Before production, name an incident commander, DB owner, security escalation
   contact and privacy decision-maker; define access approval and audit retention.

See [runbook](06-operations-runbook.md) and [release gate](07-release-readiness-and-rollback.md).
