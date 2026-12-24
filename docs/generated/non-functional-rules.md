# Non-functional rules and scaling guidance

## Required invariants
See [rule inventory](14-rule-inventory.md): bounded inputs/resources
(RULE-BOUNDS-001), owner authorization (RULE-OWNER-001), permanent replay
(RULE-IDEMPOTENCY-001), fail-closed production (RULE-CONFIG-001) and safe
versioned errors (RULE-ERROR-001). No automatic retry of uncertain writes.
Do not add external calls without explicit connect/read/overall budgets.

## Observed budgets versus proof
The [technical map](04-technical-map.md) lists configured pool/query/server
limits. Configuration does not prove cancellation, JSON body enforcement,
transaction rollback, cleanup boundedness or production safety; verify those.
The frontend implements a 10-second abort budget and 256 KiB response-read cap;
parent reports its 74 tests passed. Backend budget execution remains pending.

## Scale intent: tens of millions of registered accounts
This is a design goal, **not measured throughput, concurrent-user capacity or a
production capacity certification**. No performance tests are in scope.

Design directions consistent with the slice:
- Stateless application instances with shared DB-backed sessions and throttles;
  do not move abuse counters into per-process maps.
- Owner-leading `(owner_id, created_at, id)` index and bounded keyset pages;
  avoid offset scans, global counts and full metadata downloads.
- Serialize vault cap/idempotency decisions by owner, not a global lock.
- Budget total DB connections as instance count × pool maximum plus migration,
  maintenance and operator reserve; max 8 per instance is not a universal sizing answer.
- Bound expiry cleanup by batch and time budget; observed replacement cleanup
  handles at most 1,000 expired rows per table per 60-second tick. Obtain execution
  and monitoring evidence before unattended operation.
- Model account/vault/index/session/throttle storage and backup growth. Permanent
  idempotency cannot be shortened silently to save storage.
- Avoid asynchronous/read-replica authorization where lag could resurrect a
  logged-out session or reveal stale owner state.

Sharding, HA topology, partitioning and capacity thresholds require a workload
and operations design. They are not implemented claims or a reason to add
microservices now. Registered-account count alone cannot size request load.

## Compatibility
Keep `/api/v1` schemas/errors and replay behavior stable. Use additive migrations
and expand/contract deployment; never make old and new instances disagree about
ownership or session validity during rollout.
