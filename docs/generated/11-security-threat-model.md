# Security threat model — metadata-only slice

This is a design/control map, **not a penetration test or security certification**.
Assets: credentials, account identity, session state, private vault metadata,
idempotency integrity, throttle state and operational secrets.

## Trust boundaries
Untrusted browser/network → backend validation/authentication → privileged
PostgreSQL connection. Build/CI and operator access form separate supply-chain
and administrative boundaries. Client-side disabled controls are not authorization.

| Threat | Required control | Residual risk / evidence |
| --- | --- | --- |
| Credential guessing | Shared DB 10 login/min/IP; supported PBKDF2 | Distributed abuse and NAT fairness remain; execution pending |
| Registration abuse | 5 registration/hour/IP; normalized unique email | No email verification; distributed signup and email enumeration policy remain review concerns |
| Cross-site mutation | CSRF on auth/vault writes, token rotation, SameSite=Lax | SameSite is defense in depth, not a CSRF replacement |
| Session theft/fixation | HttpOnly/Secure production cookie, session rotation/invalidation, idle/absolute limits | Compromised device/XSS can still act as user; browser/security evidence pending |
| Insecure direct object access | Owner from session; owner predicates; foreign/missing identical 404 | Validate every read and cursor; UI filtering insufficient |
| Race/replay | Unique owner-key and atomic owner cap | Verify concurrency; uniqueness alone does not enforce account cap |
| SQL/XSS injection | Parameterized queries; bounded DTOs; text rendering | Implementation and negative tests pending |
| Resource exhaustion | JSON/pages/pools/queues/timeouts bounded | Hashing cost and cleanup require bounded behavior; no capacity claim |
| Forwarded-IP spoofing | Ignore forwarded headers | Proxy can concentrate users onto one source address |
| Sensitive information in errors/logs | Safe envelope, redaction, correlation IDs without PII | Inspect filters and framework error paths, not only controllers |
| Supply-chain compromise | Lockfile, pinned images/Actions, scans | A pin/checksum proves identity/integrity, not absence of vulnerabilities |

## Deployment conditions
Fail closed on insecure production configuration. Never expose dev servers or
activate `dev` publicly. Require production TLS and restricted DB credentials.
Protect Spring Session persisted attributes from untrusted writes; no arbitrary
serialized objects from clients. Verify security headers and default-deny routing.

## Explicitly absent guarantees
No E2EE, content encryption protocol, MFA, verified mailbox, password recovery,
nominee authorization or safe legacy-release proof exists in this slice.
Password hashing does not provide those guarantees.

See [controls](08-data-classification-and-controls.md) and
[release readiness](07-release-readiness-and-rollback.md).
