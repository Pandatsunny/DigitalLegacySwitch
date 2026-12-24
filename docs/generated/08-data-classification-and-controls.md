# Data classification and controls

| Data | Classification | Required controls |
| --- | --- | --- |
| Email, account ID, vault name/owner/time | Confidential personal metadata | Owner-scoped access, encrypted production transport/storage/backups, no raw log bodies |
| Password plaintext | Restricted transient secret | TLS, bounded input, supported PBKDF2; never persist or log plaintext |
| Password hash | Restricted verifier | DB least privilege, protected backups, no API exposure |
| Session identifiers/attributes and CSRF tokens | Restricted authentication data | HttpOnly session cookie, production Secure, SameSite=Lax, CSRF checks, expiry; never analytics/local-storage credentials |
| Remote IP / throttle subject hash | Confidential personal/abuse data | Minimized retention, secret protection, no claim hashing makes data anonymous |
| DB/throttle/CI secrets | Restricted operational secrets | Environment/secret manager, redaction, controlled rotation |
| Correlation ID and operation/status | Internal telemetry | No embedded identity/secret; bounded format/cardinality |

Encryption-at-rest, TLS termination, backup encryption and operator access controls
are production requirements, **not verified infrastructure properties**.
The observed migration stores only password hashes, not vault content.

## Input and output controls
16 KiB JSON, email/password/name bounds, bounded pagination and unknown-field
handling protect resource use. Render names as text; safe backend errors must not
expose SQL, internal classes or submitted secrets. No file upload endpoint exists.

## Privacy/legal boundary
India is the initial product market in the historical design. No legal compliance
certification or mandatory hosting-location claim is made. Obtain current
privacy/consent/retention review before production. Registration does not verify
mailbox control. No implemented account deletion, export, recovery or nominee consent
workflow is claimed.

See [lifecycle](12-data-lifecycle.md) and [threat model](11-security-threat-model.md).
