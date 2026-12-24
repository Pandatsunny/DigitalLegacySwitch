package app.digitallegacy.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.util.Objects;

@Configuration(proxyBeanMethods = false)
public class RuntimeConfiguration {
    public static final String CONNECTION_BUDGET_SQL = "SET statement_timeout = '3s'; SET lock_timeout = '2s'; SET idle_in_transaction_session_timeout = '5s'";
    public RuntimeConfiguration(Environment environment) {
        validate(environment);
    }

    public static void validate(Environment environment) {
        String url = environment.getProperty("spring.datasource.url", "");
        String user = environment.getProperty("spring.datasource.username", "");
        String password = environment.getProperty("spring.datasource.password", "");
        String secret = environment.getProperty("dls.throttle-secret", "");
        boolean dev = environment.acceptsProfiles(Profiles.of("dev"));
        if (!url.startsWith("jdbc:postgresql:") || !StringUtils.hasText(user) || !StringUtils.hasText(password)
                || secret.length() < 32 || secret.length() > 256) {
            throw new IllegalStateException("Explicit PostgreSQL credentials and a 32..256 character throttle secret are required.");
        }
        if (dev && (environment.acceptsProfiles(Profiles.of("prod", "production"))
                || !Objects.equals(environment.getProperty("server.address"), "127.0.0.1"))) {
            throw new IllegalStateException("The dev profile is restricted to loopback and cannot coexist with production.");
        }
        if (!Objects.equals(environment.getProperty("server.forward-headers-strategy", "none"), "none")) {
            throw new IllegalStateException("Forwarded headers are not trusted in this slice.");
        }
        bounded(environment, "spring.datasource.hikari.maximum-pool-size", 8, 1, 16);
        bounded(environment, "spring.datasource.hikari.minimum-idle", 1, 0, 16);
        bounded(environment, "spring.datasource.hikari.connection-timeout", 3000, 250, 5000);
        bounded(environment, "spring.datasource.hikari.validation-timeout", 1000, 250, 5000);
        bounded(environment, "spring.datasource.hikari.data-source-properties.connectTimeout", 3, 1, 5);
        bounded(environment, "spring.datasource.hikari.data-source-properties.socketTimeout", 5, 1, 10);
        duration(environment, "spring.jdbc.template.query-timeout", "3s", 1, 3);
        duration(environment, "spring.transaction.default-timeout", "5s", 1, 5);
        if (!Objects.equals(environment.getProperty("spring.datasource.hikari.connection-init-sql", CONNECTION_BUDGET_SQL),
                CONNECTION_BUDGET_SQL) || url.matches("(?is).*[?&](connecttimeout|sockettimeout|options)=.*")) {
            throw new IllegalStateException("Database URL and connection initialization must preserve execution budgets.");
        }
    }

    private static void bounded(Environment environment, String name, int fallback, int min, int max) {
        int value = environment.getProperty(name, Integer.class, fallback);
        if (value < min || value > max) throw new IllegalStateException("Out-of-bounds configuration: " + name);
    }

    private static void duration(Environment environment, String name, String fallback, int min, int max) {
        java.time.Duration value = org.springframework.boot.convert.DurationStyle.detectAndParse(
                environment.getProperty(name, fallback));
        if (value.compareTo(java.time.Duration.ofSeconds(min)) < 0 || value.compareTo(java.time.Duration.ofSeconds(max)) > 0)
            throw new IllegalStateException("Out-of-bounds configuration: " + name);
    }

    @Bean Clock systemClock() { return Clock.systemUTC(); }

    @Bean PasswordEncoder passwords() {
        return new Pbkdf2PasswordEncoder("", 16, 600_000,
                Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256);
    }

    @Bean CookieSerializer cookieSerializer(Environment environment) {
        DefaultCookieSerializer cookie = new DefaultCookieSerializer();
        cookie.setCookieName("DLS_SESSION");
        cookie.setCookiePath("/");
        cookie.setUseHttpOnlyCookie(true);
        cookie.setSameSite("Lax");
        cookie.setUseSecureCookie(!environment.acceptsProfiles(Profiles.of("dev")));
        cookie.setUseBase64Encoding(false);
        return cookie;
    }
}
