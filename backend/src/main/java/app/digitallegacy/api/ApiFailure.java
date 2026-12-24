package app.digitallegacy.api;

public final class ApiFailure extends RuntimeException {
    public enum Code {
        VALIDATION_FAILED(400, "The request is invalid."),
        AUTHENTICATION_REQUIRED(401, "Authentication is required."),
        INVALID_CREDENTIALS(401, "Invalid credentials."),
        CSRF_INVALID(403, "A valid CSRF token is required."),
        VAULT_NOT_FOUND(404, "Vault not found."),
        ACCOUNT_CONFLICT(409, "The account could not be created."),
        IDEMPOTENCY_CONFLICT(409, "The key was already used for a different request."),
        VAULT_LIMIT_REACHED(409, "The vault limit has been reached."),
        RATE_LIMITED(429, "Too many attempts. Try again later."),
        PAYLOAD_TOO_LARGE(413, "The request exceeds the size limit."),
        DEPENDENCY_UNAVAILABLE(503, "The service is temporarily unavailable."),
        INTERNAL_ERROR(500, "The request could not be completed.");

        public final int status;
        public final String detail;
        Code(int status, String detail) { this.status = status; this.detail = detail; }
    }

    private final Code code;
    public ApiFailure(Code code) { super(code.detail); this.code = code; }
    public Code code() { return code; }
}
