package app.digitallegacy;

import app.digitallegacy.config.RuntimeConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.session.web.http.CookieSerializer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class SecurityGuardTest {
    private MockEnvironment valid() {
        return new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://127.0.0.1:5432/postgres")
                .withProperty("spring.datasource.username", "test-only")
                .withProperty("spring.datasource.password", "test-only")
                .withProperty("dls.throttle-secret", "test-only-secret-of-at-least-32-characters");
    }

    @Test
    void productionConfigurationFailsClosedAndDevCannotBindPublicly() {
        assertThatThrownBy(() -> RuntimeConfiguration.validate(new MockEnvironment())).isInstanceOf(IllegalStateException.class);
        for (String property : List.of("spring.datasource.url", "spring.datasource.username", "spring.datasource.password", "dls.throttle-secret")) {
            assertThatThrownBy(() -> RuntimeConfiguration.validate(valid().withProperty(property, ""))).isInstanceOf(IllegalStateException.class);
        }
        assertThatThrownBy(() -> RuntimeConfiguration.validate(valid().withProperty("spring.datasource.url", "jdbc:h2:mem:test")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> RuntimeConfiguration.validate(valid().withProperty("server.forward-headers-strategy", "framework")))
                .isInstanceOf(IllegalStateException.class);
        MockEnvironment dev = valid();
        dev.setActiveProfiles("dev");
        assertThatThrownBy(() -> RuntimeConfiguration.validate(dev)).isInstanceOf(IllegalStateException.class);
        dev.withProperty("server.address", "127.0.0.1");
        assertThatCode(() -> RuntimeConfiguration.validate(dev)).doesNotThrowAnyException();
        dev.setActiveProfiles("dev", "production");
        assertThatThrownBy(() -> RuntimeConfiguration.validate(dev)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void productionCookieAlwaysSecureEvenWhenRequestIsHttp() throws Exception {
        var config = new RuntimeConfiguration(valid());
        var method = RuntimeConfiguration.class.getDeclaredMethod("cookieSerializer", org.springframework.core.env.Environment.class);
        method.setAccessible(true);
        CookieSerializer serializer = (CookieSerializer) method.invoke(config, valid());
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        serializer.writeCookieValue(new CookieSerializer.CookieValue(request, response, "not-a-real-session"));
        assertThat(response.getHeader("Set-Cookie")).contains("DLS_SESSION=", "Secure", "HttpOnly", "SameSite=Lax", "Path=/");
    }

    @Test
    void configurationCannotDisableDatabaseBudgets() {
        for (String property : List.of("spring.datasource.hikari.maximum-pool-size",
                "spring.datasource.hikari.connection-timeout", "spring.datasource.hikari.validation-timeout",
                "spring.datasource.hikari.data-source-properties.connectTimeout",
                "spring.datasource.hikari.data-source-properties.socketTimeout")) {
            assertThatThrownBy(() -> RuntimeConfiguration.validate(valid().withProperty(property, "0")))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> RuntimeConfiguration.validate(valid().withProperty(property, "99999")))
                    .isInstanceOf(IllegalStateException.class);
        }
        for (String property : List.of("spring.jdbc.template.query-timeout", "spring.transaction.default-timeout")) {
            assertThatThrownBy(() -> RuntimeConfiguration.validate(valid().withProperty(property, "0s")))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> RuntimeConfiguration.validate(valid().withProperty(property, "60s")))
                    .isInstanceOf(IllegalStateException.class);
        }
        assertThatThrownBy(() -> RuntimeConfiguration.validate(valid().withProperty(
                "spring.datasource.url", "jdbc:postgresql://127.0.0.1/db?socketTimeout=0"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> RuntimeConfiguration.validate(valid().withProperty(
                "spring.datasource.hikari.connection-init-sql", "SET statement_timeout=0"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void sourceLayeringForbiddenApisAndNoDisabledTests() throws Exception {
        try (var paths = Files.walk(Path.of("src/main/java"))) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                String code = Files.readString(path);
                assertThat(code).as(path.toString()).doesNotContain("ObjectInputStream", "Runtime.exec", "ProcessBuilder",
                        "Thread.sleep", "System.exit", "newCachedThreadPool", "newFixedThreadPool",
                        "java.util.Random", "BCrypt", ".csrf().disable", "Instant.now(", "System.currentTimeMillis(");
                if (path.toString().endsWith("Controller.java")) {
                    assertThat(code).doesNotContain("JdbcTemplate", "app.digitallegacy.repository", "@Transactional");
                }
            }
        }
        try (var paths = Files.walk(Path.of("src/test/java"))) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".java") && !p.endsWith("SecurityGuardTest.java")).toList()) {
                assertThat(Files.readString(path)).doesNotContain("@Disabled", "Thread.sleep(");
            }
        }
        String pom = Files.readString(Path.of("pom.xml"));
        var dependencyBlocks = java.util.regex.Pattern.compile("<dependency>.*?</dependency>", java.util.regex.Pattern.DOTALL).matcher(pom);
        while (dependencyBlocks.find()) {
            assertThat(dependencyBlocks.group()).doesNotContain("<version>LATEST", "<version>RELEASE", "<version>[", "<version>(", "-SNAPSHOT</version>");
        }
        assertThat(pom).contains("<requireUpperBoundDeps", "<requireReleaseDeps", "<failBuildOnCVSS>7.0",
                "<id>security</id>", "<exclude>com.h2database:h2");
    }

    @Test
    void allControllersAndServicesHaveExplicitIntegrationCoverage() throws Exception {
        var coverage = java.util.Map.of(
                "AuthController", "registrationNormalizesPersistsDoesNotLoginAndNeverExposesHash",
                "VaultController", "vaultOwnershipIdempotencyAndNameValidation",
                "AccountService", "concurrentIdempotencyAndNormalizedAccountUniqueness",
                "VaultService", "concurrentQuotaAt100And101AndReplayAtQuota");
        String tests = Files.readString(Path.of("src/test/java/app/digitallegacy/ApiTest.java"));
        try (var paths = Files.walk(Path.of("src/main/java"))) {
            for (Path path : paths.filter(p -> p.toString().matches(".*(Controller|Service)\\.java")).toList()) {
                String name = path.getFileName().toString().replace(".java", "");
                assertThat(coverage).containsKey(name);
                assertThat(tests).contains("void " + coverage.get(name) + "(");
            }
        }
    }
}
