# Change-impact patterns

| Requirement phrases | Capabilities / rules | Inspect | Evidence required |
| --- | --- | --- | --- |
| signup, email normalization, password length | CAP-REGISTER; RULE-ACCOUNT-001 | Backend auth validation, uniqueness migration, frontend forms, contract | Boundary and concurrent duplicate registration |
| login, logout, remember me, expiry, cookie | CAP-SESSION; RULE-AUTH-001, RULE-CSRF-001 | Session persistence, filters, cookie config, frontend token lifecycle | Fixation, expiry, logout and CSRF tests |
| vault name, create twice, quota | CAP-VAULT-CREATE; RULE-VAULT-001, RULE-IDEMPOTENCY-001 | Transaction/locking, unique owner-key, UI retry state | Concurrent replay and 100-vault boundary |
| list, cursor, owner isolation | CAP-VAULT-READ; RULE-OWNER-001, RULE-PAGE-001 | Owner predicates, composite index, cursor parser | Cross-owner 404 and page boundaries |
| proxy, IP, brute force | CAP-REGISTER, CAP-SESSION; RULE-THROTTLE-001 | Shared throttle, deployment addressing, no forwarded-header trust | Multi-instance/IP and spoofing behavior |
| uploads, encryption, nominee, reminder, subscription | Future scope only | Historical proposals and new approved design | Separate scope/security gate; never enable placeholders alone |
| millions of users, scaling | All; RULE-BOUNDS-001 | Pool budget, index design, session/throttle retention, DB topology | Capacity plan; no unsupported throughput promise |

Update [runtime flows](03-runtime-flows.md), [rules](14-rule-inventory.md),
[contracts](machine/api-contract-catalog.yaml) and [coverage](13-documentation-validation-and-coverage.md)
with each behavior change. Exact code/test references remain pending until files
and execution reports exist; area labels above are guidance, not invented classes.
