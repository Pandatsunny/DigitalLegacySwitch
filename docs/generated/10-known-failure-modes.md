# Known failure modes

“Known” means anticipated by design, not observed incidents.

| Failure | Required safe result | Detection / verification gap |
| --- | --- | --- |
| DB down or pool exhausted | No success-shaped auth/write fallback | Bounded timeout/error tests pending |
| Lost create response | Original key replay yields one original result | Concurrent replay/transport uncertainty tests pending |
| Two creates at the 100-vault cap | At most 100 committed vaults | Atomic owner-lock/cap test pending |
| Key reused with changed name | 409; existing record unchanged | OpenAPI specifies normalized name equality; execution pending |
| Foreign vault ID/cursor | No other owner data; foreign GET same 404 as missing | Isolation tests pending |
| CSRF stale after auth | Reject mutation; explicit token refresh | Frontend tests parent-reported passed; backend proof pending |
| Idle/absolute session expired | Protected access fails, no revival by activity | Exact-boundary tests pending |
| Proxy collapses remote addresses | Shared IP quota can throttle many owners | Deployment topology review required; do not trust spoofed forwarding |
| Failed session cleanup | Expired rows accumulate even if access expires | Bounded custom cleanup source observed; execution/monitoring pending |
| Migration incompatible with prior binary | Stop rollout; preserve DB; forward fix or compatible binary rollback | Restore/rollback rehearsal pending |
| Dependency scan profile mismatch | Scan may silently not execute | Align CI/POM and inspect report, not just Maven exit code |
| Unverified email mistaken for proof of identity | Incorrect trust/customer expectations | Label unverified; do not enable nominee/recovery features |

No notification, billing or release-worker incidents apply to this slice.
Future hazards remain in the [historical architecture](../proposed-architecture.md).
