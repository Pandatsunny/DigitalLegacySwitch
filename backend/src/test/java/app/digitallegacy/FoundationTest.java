package app.digitallegacy;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** First RED: the actual PostgreSQL schema and persisted uniqueness must exist. */
class FoundationTest {
    @Test
    void migrationsCreateAccountVaultAndSharedSessionTables() throws Exception {
        try (EmbeddedPostgres postgres = EmbeddedPostgres.builder().setPort(0).start()) {
            SpringApplication app = new SpringApplication(Application.class);
            Map<String, String> properties = Map.of(
                    "server.port", "0",
                    "spring.datasource.url", postgres.getJdbcUrl("postgres", "postgres"),
                    "spring.datasource.username", "postgres",
                    "spring.datasource.password", "test-only-isolated",
                    "dls.throttle-secret", "test-only-secret-with-at-least-thirty-two-characters");
            try (ConfigurableApplicationContext context = app.run(properties.entrySet().stream()
                    .map(entry -> "--" + entry.getKey() + "=" + entry.getValue()).toArray(String[]::new))) {
                JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
                assertThat(jdbc.queryForObject("select count(*) from information_schema.tables where "
                        + "table_schema='public' and table_name in ('accounts','vaults','spring_session','auth_throttle')",
                        Integer.class)).isEqualTo(4);
            }
        }
    }
}
