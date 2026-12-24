# DigitalLegacySwitch

First implementation slice: email/password registration, login/logout/protected
session, and **metadata-only named owner vaults** (create/get/list).
Registered emails are **unverified**; registration does not sign you in.

**Implementation and verification are in progress.** Commands below target the
repository layout being implemented. See the [evidence ledger](docs/generated/13-documentation-validation-and-coverage.md)
for actual results and blockers; this is not a production-ready release claim.

Uploads, password storage, E2EE, nominees, policies, reminders, release and
billing are **not implemented**; future-feature UI controls must remain disabled.
Vault metadata is not a secure content store or legal inheritance mechanism.

## Prerequisites
- Maintained, patched **Java 17** and **Maven 3.9.9–3.x** on PATH.
  The local reported Java 17.0.11 is stale; upgrade before production use.
- **Node 24.24.0**, matching `.nvmrc`, and npm 11.
- Docker Engine/Desktop with Compose v2 for local **PostgreSQL 17**.
  Alternatively provision your own local PostgreSQL and set the DB variables.
- PowerShell for the supplied setup scripts.

The observed backend POM declares Spring Boot **4.2.1**; final resolved version
and Java compatibility await the backend build report. Do not substitute the
unrelated original workspace's stack.

## Local setup
Run from this repository root:

```powershell
java -version
mvn -version
node --version
npm --version
.\scripts\Initialize-Development.ps1
.\scripts\Test-DevelopmentSetup.ps1
docker compose up -d --wait database
docker compose ps
```

Initialize creates ignored `.env` with five settings, including independently
generated 32-byte database and throttle secrets. It never prints the secrets
and refuses to overwrite an existing file. Keep `.env` private.
Compose automatically reads `.env`; **Spring Boot does not**.
The database binds only `127.0.0.1:5432` and stores data in a named volume.
The PostgreSQL 17 image is digest-pinned in `compose.yaml`.
Docker is unavailable in the current verification environment, so Compose has
**not** been runtime-tested.

## Start backend
In a PowerShell terminal at repository root, load only the approved settings.
Splitting on the first `=` preserves Base64 password padding. Do not execute
`.env` content as PowerShell:

```powershell
$allowed = @('DLS_DB_URL', 'DLS_DB_USERNAME', 'DLS_DB_PASSWORD', 'DLS_THROTTLE_SECRET', 'SPRING_PROFILES_ACTIVE')
foreach ($line in Get-Content -LiteralPath .env) {
    if ([string]::IsNullOrWhiteSpace($line) -or $line.TrimStart().StartsWith('#')) {
        continue
    }
    $pair = $line -split '=', 2
    if ($pair.Count -ne 2 -or $allowed -notcontains $pair[0]) {
        throw 'Unexpected development environment setting.'
    }
    [Environment]::SetEnvironmentVariable($pair[0], $pair[1], 'Process')
}
mvn -f backend/pom.xml spring-boot:run
```

The supplied `.env` uses:
`DLS_DB_URL=jdbc:postgresql://127.0.0.1:5432/digitallegacy`,
`DLS_DB_USERNAME=digitallegacy`, and `SPRING_PROFILES_ACTIVE=dev`.
Never publish database credentials. The `dev` profile is a loopback HTTP
exception, not a deployment profile. Backend defaults to port 8080.

Keep `DLS_THROTTLE_SECRET` stable across backend restarts and shared by instances
using the same throttle database. Do not regenerate it on each process start.
Production requires managed, coordinated secret rotation. If an older local
`.env` has only four settings, add an independently generated secret through a
reviewed setup update; initialization deliberately will not overwrite that file.

## Start frontend
In a second terminal at repository root:

```powershell
Set-Location frontend
npm ci
npm run dev
```

Open **http://127.0.0.1:5173**. Observed Vite configuration binds loopback and
proxies `/api` to `http://localhost:8080`. Keep browser requests on the frontend
origin so session cookies and CSRF handling remain coherent.
The development server is not production hosting.

## Tests and dependency checks
From repository root:

```powershell
.\scripts\Test-DevelopmentSetup.ps1
mvn -f backend/pom.xml --batch-mode --no-transfer-progress verify
Push-Location frontend
try {
    npm ci
    npm test
    npm run typecheck
    npm run build
    npm audit --audit-level=high
}
finally {
    Pop-Location
}
```

Backend tests are intended to use real **embedded PostgreSQL**, not H2; they do
not require the Compose database. Native binary download/platform compatibility
and actual test outcomes await the backend report. No performance tests are planned.
The current POM defaults the embedded binary BOM to PostgreSQL **14.25.0**, with
`-Ppostgres17` selecting **17.12.0**. Real PostgreSQL 14 tests do not establish
PostgreSQL 17 parity; obtain the PG17-profile result before release against
the pinned Compose PostgreSQL 17 target:

```powershell
mvn -f backend/pom.xml --batch-mode --no-transfer-progress -Ppostgres17 verify
```

The currently observed POM audit profile is:

```powershell
mvn -f backend/pom.xml --batch-mode --no-transfer-progress -Pdependency-audit -DskipTests verify
```

Optional `NVD_API_KEY` belongs in the process environment/CI secret store.
**CI currently invokes `-Psecurity` instead: this mismatch must be fixed by the
backend/integration owner.** A Maven exit code with an unused profile does not
prove a security scan ran. Backend audit and GitHub CI remain pending.
Parent reports **74 frontend tests across 3 suites passed**, strict TypeScript/
Vite production build passed, and npm audit reported **0 vulnerabilities**.
These results do not establish backend correctness or live auth integration.

## Using the first slice
1. Register with a normalized unique email (3–254 characters) and password
   (12–128 characters); then log in separately.
2. Create a named vault (trimmed name 1–100; maximum 100 per account).
3. Browse only your own metadata, in bounded pages.
4. Log out. Sessions also expire after 30 minutes idle or 8 hours absolute.

The client must obtain `/api/v1/auth/csrf` before state changes and refetch after
authentication changes. Vault creation requires a UUID `Idempotency-Key`;
same owner/key/payload replays the original result, different payload conflicts.
Keep the original key for an explicit retry after an uncertain response.

API authority: [backend OpenAPI](backend/openapi.yaml), now present and inspected.
See [runtime flows](docs/generated/03-runtime-flows.md) and the
[contract catalog](docs/generated/machine/api-contract-catalog.yaml).

## Stop safely
Stop development servers with Ctrl+C. Stop PostgreSQL without deleting its data:

```powershell
docker compose stop database
```

Do not remove the database volume or run destructive down migrations as rollback.
See [release/rollback](docs/generated/07-release-readiness-and-rollback.md).

## Documentation and evidence
- [Living documentation index](docs/generated/README.md)
- [Coverage and pending evidence](docs/generated/13-documentation-validation-and-coverage.md)
- [Dependency risk register](docs/generated/dependency-risk-register.md)
- [Historical discussion and proposals](docs/README.md)

Architectural scale intent is tens of millions of **registered accounts**,
not measured concurrent throughput. Production SLOs, operations ownership,
backup restoration and legal/privacy review remain open.

Parent-reported browser checks confirmed Vite HTTP 200 and a genuine
backend-unavailable 502 showing a reconnect error (not a signed-out or empty
success screen). Responsive login checks at 390×844 and 1440×1000 showed no
horizontal overflow **with `/auth/me` mocked as 401**; the mock was removed.
This is partial UI evidence, **not real backend/browser integration**.
