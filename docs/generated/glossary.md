# Glossary

| Term | Stable meaning |
| --- | --- |
| Account owner | Signed-in account authorized to access its own metadata |
| Vault | First slice: named metadata record, not uploaded content or a password store |
| Unverified email | Normalized account identifier; ownership of the mailbox has not been demonstrated |
| Session | DB-backed authentication state with 30-minute idle and 8-hour absolute limits |
| CSRF token | Anti-cross-site-request-forgery token, obtained separately and refreshed after authentication changes |
| Idempotency key | UUID identifying an owner's create request for permanent lifetime deduplication |
| Cursor | Opaque position in a bounded owner-scoped list; not authorization |
| Nominee | Future intended recipient; no implemented permissions in this slice |
| Trusted contact | Future release approver, not implicitly a recipient |
| E2EE | End-to-end encryption; not implemented or implied by password hashing |
| Release / handover | Future authorized disclosure; not legal ownership transfer or proof of death |
| Registered scale intent | Architectural goal of tens of millions of accounts, not measured concurrency or throughput |

Historical terms and unresolved choices remain in the
[requirements register](../requirements-and-decisions.md).
