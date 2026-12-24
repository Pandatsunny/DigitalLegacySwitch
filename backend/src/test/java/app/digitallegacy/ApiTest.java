package app.digitallegacy;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.*;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** Real HTTP, real migrations, real PostgreSQL; no mock repository or H2. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ApiTest {
    static final String PASSWORD = "correct horse battery";
    static final JsonMapper JSON = JsonMapper.builder().build();
    EmbeddedPostgres postgres;
    ConfigurableApplicationContext app;
    JdbcTemplate jdbc;
    MutableClock clock;
    String base;

    @BeforeAll
    void start() throws Exception {
        postgres = EmbeddedPostgres.builder().setPort(0).start();
        app = startNode();
        jdbc = app.getBean(JdbcTemplate.class);
        clock = app.getBean(MutableClock.class);
        base = base(app);
    }

    ConfigurableApplicationContext startNode() {
        return new SpringApplication(Application.class, TimeConfig.class).run(
                "--server.port=0", "--spring.profiles.active=dev",
                "--spring.datasource.url=" + postgres.getJdbcUrl("postgres", "postgres"),
                "--spring.datasource.username=postgres", "--spring.datasource.password=isolated-test-only",
                "--dls.throttle-secret=test-only-shared-secret-at-least-thirty-two-characters",
                "--logging.level.root=WARN");
    }

    static String base(ConfigurableApplicationContext node) {
        return "http://127.0.0.1:" + ((WebServerApplicationContext) node).getWebServer().getPort() + "/api/v1";
    }

    @AfterAll
    void stop() throws Exception {
        if (app != null) app.close();
        if (postgres != null) postgres.close();
    }

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE accounts, vaults, auth_throttle, spring_session CASCADE");
        clock.set(Instant.parse("2026-12-24T00:00:00Z"));
    }

    Client client() { return new Client(base); }

    Client owner(String email) throws Exception {
        Client client = client();
        assertThat(client.post("/auth/register", Map.of("email", email, "password", PASSWORD)).statusCode()).isEqualTo(201);
        assertThat(client.post("/auth/login", Map.of("email", email, "password", PASSWORD)).statusCode()).isEqualTo(200);
        return client;
    }

    @Test
    void registrationNormalizesPersistsDoesNotLoginAndNeverExposesHash() throws Exception {
        Client c = client();
        HttpResponse<String> registered = c.post("/auth/register", Map.of("email", "  Owner@Example.com  ", "password", PASSWORD));
        assertThat(registered.statusCode()).isEqualTo(201);
        assertThat(JSON.readTree(registered.body()).properties()).hasSize(2);
        assertThat(JSON.readTree(registered.body()).get("email").asString()).isEqualTo("owner@example.com");
        assertThat(registered.body()).doesNotContain("password", "hash", PASSWORD);
        assertError(c.get("/auth/me"), 401, "AUTHENTICATION_REQUIRED");
        assertThat(jdbc.queryForObject("select password_hash from accounts", String.class)).doesNotContain(PASSWORD);
        assertError(c.post("/auth/register", Map.of("email", "OWNER@example.com", "password", PASSWORD)), 409, "ACCOUNT_CONFLICT");
    }

    @Test
    void csrfRequiredEvenForRegisterLoginLogoutAndRotates() throws Exception {
        Client c = client();
        Map<String, String> credentials = Map.of("email", "csrf@example.com", "password", PASSWORD);
        for (String path : new String[]{"/auth/register", "/auth/login", "/auth/logout"}) {
            assertError(c.request("POST", path, JSON.writeValueAsString(credentials), null, null), 403, "CSRF_INVALID");
        }
        assertThat(c.post("/auth/register", credentials).statusCode()).isEqualTo(201);
        String beforeLogin = c.token();
        String beforeCookie = c.sessionCookie();
        assertThat(c.request("POST", "/auth/login", JSON.writeValueAsString(credentials), beforeLogin, null).statusCode()).isEqualTo(200);
        assertThat(c.sessionCookie()).isNotEqualTo(beforeCookie);
        assertError(c.request("POST", "/auth/logout", "", beforeLogin, null), 403, "CSRF_INVALID");
        String authenticatedToken = c.token();
        assertThat(authenticatedToken).isNotEqualTo(beforeLogin);
        assertThat(c.request("POST", "/auth/logout", "", authenticatedToken, null).statusCode()).isEqualTo(204);
        assertError(c.get("/auth/me"), 401, "AUTHENTICATION_REQUIRED");
        assertThat(c.token()).isNotEqualTo(authenticatedToken);
    }

    @Test
    void genericCredentialFailuresDoNotDiscloseExistence() throws Exception {
        Client c = owner("known@example.com");
        c.post("/auth/logout", Map.of());
        HttpResponse<String> absent = c.post("/auth/login", Map.of("email", "absent@example.com", "password", PASSWORD));
        HttpResponse<String> wrong = c.post("/auth/login", Map.of("email", "known@example.com", "password", "wrong-password"));
        assertError(absent, 401, "INVALID_CREDENTIALS");
        assertError(wrong, 401, "INVALID_CREDENTIALS");
        assertThat(JSON.readTree(absent.body()).get("detail")).isEqualTo(JSON.readTree(wrong.body()).get("detail"));
    }

    @Test
    void rejectsUnknownPropertiesAndInvalidBoundaries() throws Exception {
        Client c = client();
        assertError(c.post("/auth/register", Map.of("email", "bad", "password", PASSWORD)), 400, "VALIDATION_FAILED");
        assertError(c.post("/auth/register", Map.of("email", "ok@example.com", "password", "a".repeat(11))), 400, "VALIDATION_FAILED");
        assertError(c.post("/auth/register", Map.of("email", "ok@example.com", "password", "a".repeat(129))), 400, "VALIDATION_FAILED");
        assertError(c.post("/auth/register", Map.of("email", "ok@example.com", "password", PASSWORD, "owner", "injected")), 400, "VALIDATION_FAILED");
    }

    @Test
    void unicodePasswordsCountCodePointsNotBytesOrUtf16AndAreNotTruncated() throws Exception {
        Client c = client();
        String password = "\uD83D\uDD10".repeat(128);
        Map<String, String> credentials = Map.of("email", "unicode@example.com", "password", password);
        assertThat(c.post("/auth/register", credentials).statusCode()).isEqualTo(201);
        assertThat(c.post("/auth/login", credentials).statusCode()).isEqualTo(200);
        assertError(c.post("/auth/login", Map.of("email", "unicode@example.com", "password", password.substring(0, 254) + "x")),
                401, "INVALID_CREDENTIALS");
    }

    @Test
    void sessionSharedAcrossNodeAndRestartAndLogoutRevokesEveryNode() throws Exception {
        Client c = owner("shared@example.com");
        try (ConfigurableApplicationContext second = startNode()) {
            c.base = base(second);
            assertThat(c.get("/auth/me").statusCode()).isEqualTo(200);
        }
        try (ConfigurableApplicationContext restarted = startNode()) {
            c.base = base(restarted);
            assertThat(c.get("/auth/me").statusCode()).isEqualTo(200);
            assertThat(c.post("/auth/logout", Map.of()).statusCode()).isEqualTo(204);
        }
        c.base = base;
        assertError(c.get("/auth/me"), 401, "AUTHENTICATION_REQUIRED");
    }

    @Test
    void idleExpiryAtThirtyMinutes() throws Exception {
        Client c = owner("idle@example.com");
        clock.advance(Duration.ofMinutes(30).minusMillis(1));
        assertThat(c.get("/auth/me").statusCode()).isEqualTo(200);
        clock.advance(Duration.ofMinutes(30));
        assertError(c.get("/auth/me"), 401, "AUTHENTICATION_REQUIRED");
    }

    @Test
    void absoluteExpiryAtEightHoursEvenWithActivity() throws Exception {
        Client c = owner("absolute@example.com");
        for (int i = 0; i < 16; i++) {
            clock.advance(Duration.ofMinutes(29));
            assertThat(c.get("/auth/me").statusCode()).isEqualTo(200);
        }
        clock.advance(Duration.ofMinutes(16));
        assertError(c.get("/auth/me"), 401, "AUTHENTICATION_REQUIRED");
    }

    @Test
    void vaultOwnershipIdempotencyAndNameValidation() throws Exception {
        Client first = owner("first@example.com");
        Client second = owner("second@example.com");
        UUID key = UUID.fromString("11111111-1111-4111-8111-111111111111");
        HttpResponse<String> created = first.vault("  Family  ", key);
        assertThat(created.statusCode()).isEqualTo(201);
        String id = JSON.readTree(created.body()).get("id").asString();
        assertThat(JSON.readTree(created.body()).get("name").asString()).isEqualTo("Family");
        assertThat(first.vault("Family", key).body()).isEqualTo(created.body());
        assertError(first.vault("Different", key), 409, "IDEMPOTENCY_CONFLICT");
        assertThat(first.get("/vaults/" + id).statusCode()).isEqualTo(200);
        HttpResponse<String> foreign = second.get("/vaults/" + id);
        HttpResponse<String> missing = second.get("/vaults/00000000-0000-4000-8000-000000000000");
        assertError(foreign, 404, "VAULT_NOT_FOUND");
        assertError(missing, 404, "VAULT_NOT_FOUND");
        assertThat(JSON.readTree(foreign.body()).get("detail")).isEqualTo(JSON.readTree(missing.body()).get("detail"));
        assertError(first.vault(" ", UUID.randomUUID()), 400, "VALIDATION_FAILED");
        assertThat(first.vault("x".repeat(100), UUID.randomUUID()).statusCode()).isEqualTo(201);
        assertError(first.vault("x".repeat(101), UUID.randomUUID()), 400, "VALIDATION_FAILED");
        assertError(first.post("/vaults", Map.of("name", "missing key")), 400, "VALIDATION_FAILED");
    }

    @Test
    void paginationUsesStableKeysetsAndRejectsInvalidLimitsAndCursor() throws Exception {
        Client c = owner("pages@example.com");
        for (int i = 0; i < 3; i++) assertThat(c.vault("Vault " + i, UUID.randomUUID()).statusCode()).isEqualTo(201);
        JsonNode first = JSON.readTree(c.get("/vaults?limit=2").body());
        assertThat(first.get("items").size()).isEqualTo(2);
        String cursor = first.get("nextCursor").asString();
        JsonNode second = JSON.readTree(c.get("/vaults?limit=2&cursor=" + cursor).body());
        assertThat(second.get("items").size()).isEqualTo(1);
        assertThat(second.get("nextCursor").isNull()).isTrue();
        assertThat(second.get("items").get(0).get("id")).isNotEqualTo(first.get("items").get(0).get("id"));
        for (String query : new String[]{"limit=0", "limit=101", "limit=no", "cursor=bad", "cursor=",
                "cursor=" + "a".repeat(255), "cursor=" + "a".repeat(256), "cursor=" + "a".repeat(257), "ownerId=bad"}) {
            assertError(c.get("/vaults?" + query), 400, "VALIDATION_FAILED");
        }
        assertThat(c.get("/vaults?limit=1").statusCode()).isEqualTo(200);
        assertThat(c.get("/vaults?limit=100").statusCode()).isEqualTo(200);
    }

    @Test
    void payloadLimitEnforcedForKnownAndStreamedUnknownLength() throws Exception {
        Client c = client();
        String oversized = " ".repeat(16385);
        String token = c.token();
        assertError(c.request("POST", "/auth/login", oversized, token, null), 413, "PAYLOAD_TOO_LARGE");
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/auth/login"))
                .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json").header("X-CSRF-TOKEN", token)
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new java.io.ByteArrayInputStream(oversized.getBytes(java.nio.charset.StandardCharsets.UTF_8))))
                .build();
        assertError(c.http.send(request, HttpResponse.BodyHandlers.ofString()), 413, "PAYLOAD_TOO_LARGE");
    }

    @Test
    void loginThrottleExactOverAndNextWindow() throws Exception {
        Client c = client();
        for (int i = 0; i < 10; i++) {
            assertError(c.post("/auth/login", Map.of("email", "unknown@example.com", "password", PASSWORD)), 401, "INVALID_CREDENTIALS");
        }
        assertError(c.post("/auth/login", Map.of("email", "unknown@example.com", "password", PASSWORD)), 429, "RATE_LIMITED");
        clock.advance(Duration.ofSeconds(60));
        assertError(c.post("/auth/login", Map.of("email", "unknown@example.com", "password", PASSWORD)), 401, "INVALID_CREDENTIALS");
    }

    @Test
    void registrationThrottleExactOverAndNextWindow() throws Exception {
        Client c = client();
        for (int i = 0; i < 5; i++) {
            assertThat(c.post("/auth/register", Map.of("email", "reg" + i + "@example.com", "password", PASSWORD)).statusCode()).isEqualTo(201);
        }
        assertError(c.post("/auth/register", Map.of("email", "over@example.com", "password", PASSWORD)), 429, "RATE_LIMITED");
        clock.advance(Duration.ofHours(1));
        assertThat(c.post("/auth/register", Map.of("email", "next@example.com", "password", PASSWORD)).statusCode()).isEqualTo(201);
    }

    @Test
    void concurrentQuotaAt100And101AndReplayAtQuota() throws Exception {
        var accounts = app.getBean(app.digitallegacy.service.AccountService.class);
        var vaults = app.getBean(app.digitallegacy.service.VaultService.class);
        UUID owner = accounts.register("quota@example.com", PASSWORD).id();
        UUID firstKey = UUID.fromString("22222222-2222-4222-8222-222222222222");
        var first = vaults.create(owner, firstKey, "first");
        for (int i = 1; i < 99; i++) vaults.create(owner, UUID.randomUUID(), "vault " + i);
        java.util.List<String> results = concurrently(2, index -> {
            try {
                vaults.create(owner, new UUID(42, index + 1), "racing " + index);
                return "created";
            } catch (app.digitallegacy.api.ApiFailure failure) { return failure.code().name(); }
        });
        assertThat(results).containsExactlyInAnyOrder("created", "VAULT_LIMIT_REACHED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vaults WHERE owner_id=?", Integer.class, owner)).isEqualTo(100);
        assertThat(vaults.create(owner, firstKey, " first ")).isEqualTo(first);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> vaults.create(owner, firstKey, "changed"))
                .isInstanceOfSatisfying(app.digitallegacy.api.ApiFailure.class,
                        e -> assertThat(e.code().name()).isEqualTo("IDEMPOTENCY_CONFLICT"));
    }

    @Test
    void concurrentIdempotencyAndNormalizedAccountUniqueness() throws Exception {
        var accounts = app.getBean(app.digitallegacy.service.AccountService.class);
        var vaults = app.getBean(app.digitallegacy.service.VaultService.class);
        java.util.List<String> registrations = concurrently(2, index -> {
            try {
                accounts.register(index == 0 ? " race@example.com " : "RACE@example.com", PASSWORD);
                return "created";
            } catch (app.digitallegacy.api.ApiFailure failure) { return failure.code().name(); }
        });
        assertThat(registrations).containsExactlyInAnyOrder("created", "ACCOUNT_CONFLICT");
        UUID owner = accounts.login("race@example.com", PASSWORD).id();
        UUID key = UUID.fromString("33333333-3333-4333-8333-333333333333");
        var results = concurrently(8, index -> vaults.create(owner, key, "shared").id().toString());
        assertThat(results).hasSize(8).containsOnly(results.get(0));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vaults", Integer.class)).isEqualTo(1);
        assertThat(concurrently(2, index -> {
            try {
                vaults.create(owner, key, index == 0 ? "shared" : "other");
                return "replayed";
            } catch (app.digitallegacy.api.ApiFailure failure) { return failure.code().name(); }
        })).containsExactlyInAnyOrder("replayed", "IDEMPOTENCY_CONFLICT");
    }

    @Test
    void atomicThrottleConcurrentAcrossNodesAndBoundedRetention() throws Exception {
        var throttle = app.getBean(app.digitallegacy.security.Throttle.class);
        try (ConfigurableApplicationContext second = startNode()) {
            var other = second.getBean(app.digitallegacy.security.Throttle.class);
            var results = concurrently(16, index -> {
                try {
                    (index % 2 == 0 ? throttle : other).attempt("login", "192.0.2.50");
                    return "allowed";
                } catch (app.digitallegacy.api.ApiFailure failure) { return failure.code().name(); }
            });
            assertThat(results.stream().filter("allowed"::equals).count()).isEqualTo(10);
            assertThat(results.stream().filter("RATE_LIMITED"::equals).count()).isEqualTo(6);
        }
        assertThat(jdbc.queryForObject("SELECT subject_hash FROM auth_throttle", String.class)).matches("[0-9a-f]{64}");
        clock.advance(Duration.ofMinutes(1).minusMillis(1));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> throttle.attempt("login", "192.0.2.50"))
                .isInstanceOf(app.digitallegacy.api.ApiFailure.class);
        clock.advance(Duration.ofMillis(1));
        throttle.attempt("login", "192.0.2.50");
        jdbc.update("INSERT INTO auth_throttle(subject_hash,operation,window_start,attempts,expires_at) "
                + "SELECT lpad(i::text,64,'0'),'register',0,1,0 FROM generate_series(1,1001) i");
        app.getBean(app.digitallegacy.security.Retention.class).cleanup();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM auth_throttle WHERE expires_at=0", Integer.class)).isEqualTo(1);
    }

    @Test
    void dependencyFailureAndSessionStoreFailureHaveSafeEnvelopes() throws Exception {
        Client c = owner("outage@example.com");
        jdbc.execute("ALTER TABLE vaults RENAME TO vaults_unavailable");
        try {
            assertError(c.get("/vaults"), 503, "DEPENDENCY_UNAVAILABLE");
        } finally { jdbc.execute("ALTER TABLE vaults_unavailable RENAME TO vaults"); }
        jdbc.execute("ALTER TABLE spring_session RENAME TO session_unavailable");
        try {
            assertError(c.get("/auth/me"), 503, "DEPENDENCY_UNAVAILABLE");
        } finally { jdbc.execute("ALTER TABLE session_unavailable RENAME TO spring_session"); }
    }

    @Test
    void postgresConstraintsAndTransactionRollbackAreReal() {
        var accounts = app.getBean(app.digitallegacy.service.AccountService.class);
        var vaults = app.getBean(app.digitallegacy.service.VaultService.class);
        UUID owner = accounts.register("rollback@example.com", PASSWORD).id();
        var template = new org.springframework.transaction.support.TransactionTemplate(
                app.getBean(org.springframework.transaction.PlatformTransactionManager.class));
        template.executeWithoutResult(status -> {
            vaults.create(owner, UUID.fromString("44444444-4444-4444-8444-444444444444"), "rolled back");
            status.setRollbackOnly();
        });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vaults", Integer.class)).isZero();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO accounts(id,email,password_hash) VALUES(?,?,?)",
                UUID.randomUUID(), "rollback@example.com", "not-a-real-hash"))
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
        UUID key = UUID.fromString("55555555-5555-4555-8555-555555555555");
        vaults.create(owner, key, "persisted");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO vaults(id,owner_id,creation_key,name,created_at) VALUES(?,?,?,?,now())",
                UUID.randomUUID(), owner, key, "duplicate"))
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
        assertThat(jdbc.queryForObject("SHOW statement_timeout", String.class)).isEqualTo("3s");
        assertThat(jdbc.queryForObject("SHOW lock_timeout", String.class)).isEqualTo("2s");
        assertThat(jdbc.queryForObject("SHOW idle_in_transaction_session_timeout", String.class)).isEqualTo("5s");
    }

    @Test
    void realDatabaseStatementBudgetCancelsWithoutRetry() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.queryForObject("SELECT pg_sleep(5)", Object.class))
                .isInstanceOf(org.springframework.dao.QueryTimeoutException.class);
    }

    @Test
    void cookiesAndSecurityHeadersAndExactPayloadLimit() throws Exception {
        Client c = client();
        HttpResponse<String> csrfResponse = c.get("/auth/csrf");
        String cookie = csrfResponse.headers().firstValue("set-cookie").orElseThrow();
        assertThat(cookie).contains("DLS_SESSION=", "HttpOnly", "SameSite=Lax", "Path=/").doesNotContain("Secure");
        assertThat(csrfResponse.headers().firstValue("x-content-type-options")).contains("nosniff");
        assertThat(csrfResponse.headers().firstValue("x-frame-options")).contains("DENY");
        String body = JSON.writeValueAsString(Map.of("email", "size@example.com", "password", PASSWORD));
        body = body + " ".repeat(16384 - body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
        assertThat(c.request("POST", "/auth/register", body, c.token(), null).statusCode()).isEqualTo(201);
    }

    @Test
    void forgedForwardedIpCannotResetLoginThrottle() throws Exception {
        Client c = client();
        String token = c.token();
        for (int i = 0; i < 11; i++) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/auth/login"))
                    .timeout(Duration.ofSeconds(15)).header("X-CSRF-TOKEN", token).header("Content-Type", "application/json")
                    .header("X-Forwarded-For", "192.0.2." + i)
                    .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("email", "x@example.com", "password", PASSWORD))))
                    .build();
            assertError(c.http.send(request, HttpResponse.BodyHandlers.ofString()), i < 10 ? 401 : 429,
                    i < 10 ? "INVALID_CREDENTIALS" : "RATE_LIMITED");
        }
    }

    @Test
    void everyEndpointResponseMatchesOpenApiSchemas() throws Exception {
        ContractAssertions contract = new ContractAssertions();
        Client c = client();
        contract.verify("/auth/csrf", "get", c.get("/auth/csrf"));
        contract.verify("/auth/me", "get", c.get("/auth/me"));
        Map<String, String> credentials = Map.of("email", "contract@example.com", "password", PASSWORD);
        contract.verify("/auth/register", "post", c.post("/auth/register", credentials));
        contract.verify("/auth/login", "post", c.post("/auth/login", credentials));
        contract.verify("/auth/me", "get", c.get("/auth/me"));
        HttpResponse<String> vault = c.vault("Contract", UUID.randomUUID());
        contract.verify("/vaults", "post", vault);
        contract.verify("/vaults", "get", c.get("/vaults"));
        contract.verify("/vaults/{id}", "get", c.get("/vaults/" + JSON.readTree(vault.body()).get("id").asString()));
        contract.verify("/vaults/{id}", "get", c.get("/vaults/00000000-0000-4000-8000-000000000000"));
        contract.verify("/auth/logout", "post", c.post("/auth/logout", Map.of()));
    }

    @Test
    void malformedLoginInputStillConsumesThrottleBudget() throws Exception {
        Client c = client();
        String token = c.token();
        for (int i = 0; i < 10; i++) {
            assertError(c.request("POST", "/auth/login", "{", token, null), 400, "VALIDATION_FAILED");
        }
        assertError(c.request("POST", "/auth/login", "{", token, null), 429, "RATE_LIMITED");
    }

    private static java.util.List<String> concurrently(int size, java.util.function.IntFunction<String> work) throws Exception {
        int workers = Math.min(size, 8);
        var executor = new java.util.concurrent.ThreadPoolExecutor(workers, workers, 0, java.util.concurrent.TimeUnit.SECONDS,
                new java.util.concurrent.ArrayBlockingQueue<>(size));
        var start = new java.util.concurrent.CountDownLatch(1);
        try {
            java.util.List<java.util.concurrent.Future<String>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < size; i++) {
                int index = i;
                futures.add(executor.submit(() -> {
                    if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("Start gate timed out");
                    return work.apply(index);
                }));
            }
            start.countDown();
            java.util.List<String> results = new java.util.ArrayList<>();
            for (var future : futures) results.add(future.get(20, java.util.concurrent.TimeUnit.SECONDS));
            return results;
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        }
    }

    static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        JsonNode body = JSON.readTree(response.body());
        assertThat(body.get("status").asInt()).isEqualTo(status);
        assertThat(body.get("errorCode").asString()).isEqualTo(code);
        assertThat(body.get("correlationId").asString()).matches("[0-9a-f-]{36}");
        assertThat(response.body()).doesNotContain("password", "SELECT", "Exception", "jdbc:", "@example");
    }

    static final class Client {
        String base;
        final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).connectTimeout(Duration.ofSeconds(3)).build();
        Client(String base) { this.base = base; }
        HttpResponse<String> get(String path) throws Exception { return request("GET", path, null, null, null); }
        String token() throws Exception {
            HttpResponse<String> response = get("/auth/csrf");
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            JsonNode body = JSON.readTree(response.body());
            assertThat(body.get("headerName").asString()).isEqualTo("X-CSRF-TOKEN");
            return body.get("token").asString();
        }
        String sessionCookie() {
            return cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals("DLS_SESSION"))
                    .map(java.net.HttpCookie::getValue).findFirst().orElse("");
        }
        HttpResponse<String> post(String path, Object body) throws Exception {
            return request("POST", path, JSON.writeValueAsString(body), token(), null);
        }
        HttpResponse<String> vault(String name, UUID key) throws Exception {
            return request("POST", "/vaults", JSON.writeValueAsString(Map.of("name", name)), token(), key.toString());
        }
        HttpResponse<String> request(String method, String path, String body, String csrf, String key) throws Exception {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(15));
            if (csrf != null) builder.header("X-CSRF-TOKEN", csrf);
            if (key != null) builder.header("Idempotency-Key", key);
            if (body != null) builder.header("Content-Type", "application/json");
            builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
            return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TimeConfig {
        @Bean @Primary MutableClock mutableClock() { return new MutableClock(); }
    }
    static final class MutableClock extends Clock {
        final AtomicReference<Instant> value = new AtomicReference<>(Instant.parse("2026-12-24T00:00:00Z"));
        void set(Instant instant) { value.set(instant); }
        void advance(Duration duration) { value.updateAndGet(t -> t.plus(duration)); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return value.get(); }
    }
}
