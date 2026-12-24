# Rule inventory

Status: **approved requirements; backend source/contract observed, execution pending;
frontend 74 tests/3 suites passed per parent report**.
Every entry below has related code area and required test scenario, not a claim
that a named test exists. API details ultimately come from backend-owned
[backend OpenAPI](../../backend/openapi.yaml), now present; use the
[contract catalog](machine/api-contract-catalog.yaml) as its normalized summary.

| Stable rule | Type / applies to | Trigger and expected behavior | Failure / exception | Code area / test evidence required |
| --- | --- | --- | --- | --- |
| RULE-ACCOUNT-001 | validation; CAP-REGISTER | Registration: email 3–254, normalized unique; password 12–128; supported PBKDF2 hash; 201 account, no auto-login | Reject invalid/duplicate; email remains unverified | Auth validation/persistence; length, normalization, duplicate race, no auto-login |
| RULE-AUTH-001 | security; CAP-SESSION | Login/protected access: DB-backed DLS_SESSION, HttpOnly, SameSite=Lax, Secure in production; 30 min idle / 8 h absolute | No session on invalid credentials; expired/logged-out session cannot authenticate; loopback dev HTTP exception only | Auth/session configuration; login, fixation, idle/absolute boundary, logout tests |
| RULE-CSRF-001 | security; all capabilities | State-changing auth/vault calls require token from GET /api/v1/auth/csrf; refetch after auth changes | Reject missing/invalid token without mutation | Security filter and client token state; missing/invalid/stale token tests |
| RULE-VAULT-001 | business; CAP-VAULT-CREATE | Create: trim name to 1–100; max 100 vaults/account enforced atomically | Invalid name or full account adds nothing | Vault transaction; whitespace/length and concurrent cap tests |
| RULE-OWNER-001 | security; CAP-VAULT-CREATE, CAP-VAULT-READ | Derive owner from authenticated session; all reads owner-scoped | GET foreign vault returns same 404 as missing; no client-selected owner | Repository predicates/authorization; second-account isolation tests |
| RULE-IDEMPOTENCY-001 | operational; CAP-VAULT-CREATE | Required UUID Idempotency-Key; unique(owner,key); same payload replays original 201 record for permanent lifetime | Different payload 409; no duplicate or uncertain-write automatic retry | Transaction/unique constraint; concurrent identical and conflicting replay tests |
| RULE-PAGE-001 | validation; CAP-VAULT-READ | GET list limit 1–100, default 20; opaque cursor and owner-scoped (created_at,id) ordering | Invalid limit/cursor safe rejection; no unbounded result | Cursor parser/query/index; boundary and stable traversal tests |
| RULE-THROTTLE-001 | security; CAP-REGISTER, CAP-SESSION | Shared DB limit: login 10/min/IP, registration 5/hour/IP; use actual remote address | Throttle excessive attempts; never trust forwarded headers | Auth throttle; multiple instances, window boundary and spoofed-header tests |
| RULE-BOUNDS-001 | operational; all capabilities | JSON max 16 KiB; bounded connection pools, IO/query timeouts; no retries of uncertain writes | Safe failure, no unbounded queue/retry or partial-success claim | Request limits/config/queries; exact limit and failure tests |
| RULE-ERROR-001 | compatibility; all capabilities | Versioned /api/v1; safe {status,errorCode,detail,correlationId} errors | No stack traces, hashes, credentials or DB details | Exception/filter handlers; envelope and leakage tests |
| RULE-CONFIG-001 | security; all capabilities | Production fails closed without required secure configuration; no source credentials | Refuse unsafe startup; dev exception is explicit and loopback-only | Startup/config validation; negative production startup tests |

OpenAPI and `VaultService` confirm payload equality after name trimming, replay
before quota, ascending owner keyset order and 1–256-character cursors.
Names/passwords count Unicode code points, names disallow controls, and password
input is not trimmed. Email uses unquoted ASCII mailbox syntax. Error strings
are defined in OpenAPI, not invented by documentation.

## Observed test references (backend execution pending)
All backend classes below are under `backend/src/test/java/app/digitallegacy/`.

| Rules | Existing test methods |
| --- | --- |
| RULE-ACCOUNT-001 | `ApiTest.registrationNormalizesPersistsDoesNotLoginAndNeverExposesHash`, `InputRulesTest.normalizedEmailAtBoundsAndAbove` |
| RULE-AUTH-001 | `ApiTest.sessionSharedAcrossNodeAndRestartAndLogoutRevokesEveryNode`, `idleExpiryAtThirtyMinutes`, `absoluteExpiryAtEightHoursEvenWithActivity` |
| RULE-CSRF-001 | `ApiTest.csrfRequiredEvenForRegisterLoginLogoutAndRotates` |
| RULE-VAULT-001, RULE-IDEMPOTENCY-001 | `ApiTest.concurrentQuotaAt100And101AndReplayAtQuota`, `concurrentIdempotencyAndNormalizedAccountUniqueness` |
| RULE-OWNER-001 | `ApiTest.vaultOwnershipIdempotencyAndNameValidation` |
| RULE-PAGE-001 | `ApiTest.paginationUsesStableKeysetsAndRejectsInvalidLimitsAndCursor` |
| RULE-THROTTLE-001 | `ApiTest.loginThrottleExactOverAndNextWindow`, `registrationThrottleExactOverAndNextWindow`, `forgedForwardedIpCannotResetLoginThrottle` |
| RULE-BOUNDS-001 | `ApiTest.payloadLimitEnforcedForKnownAndStreamedUnknownLength`, `atomicThrottleConcurrentAcrossNodesAndBoundedRetention`, `realDatabaseStatementBudgetCancelsWithoutRetry` |
| RULE-ERROR-001 | `ApiTest.dependencyFailureAndSessionStoreFailureHaveSafeEnvelopes`, `everyEndpointResponseMatchesOpenApiSchemas` |
| RULE-CONFIG-001 | `SecurityGuardTest.productionConfigurationFailsClosedAndDevCannotBindPublicly`, `productionCookieAlwaysSecureEvenWhenRequestIsHttp`, `configurationCannotDisableDatabaseBudgets` |

See [capabilities](01-business-capabilities.md), [entities](15-entity-attribute-catalog.md)
and the [machine inventory](machine/rule-inventory.yaml).
