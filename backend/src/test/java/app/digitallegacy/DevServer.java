package app.digitallegacy;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Local-only development tool, excluded from the production jar.
 * Runs an ephemeral real PostgreSQL plus the dev API. Ctrl+C closes both.
 */
public final class DevServer {
    private static final Logger LOG = LoggerFactory.getLogger(DevServer.class);
    private DevServer() { }

    public static void main(String[] args) throws Exception {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        try (EmbeddedPostgres postgres = EmbeddedPostgres.builder().setPort(0)
                .setServerConfig("listen_addresses", "127.0.0.1").start()) {
            SpringApplication application = new SpringApplication(Application.class);
            application.setRegisterShutdownHook(false);
            try (ConfigurableApplicationContext api = application.run("--spring.profiles.active=dev",
                    "--spring.datasource.url=" + postgres.getJdbcUrl("postgres", "postgres"),
                    "--spring.datasource.username=postgres", "--spring.datasource.password=" + secret,
                    "--dls.throttle-secret=" + secret, "--server.port=" + System.getProperty("dls.dev.port", "8080"))) {
                AtomicBoolean stopped = new AtomicBoolean();
                Thread shutdown = new Thread(() -> {
                    if (stopped.compareAndSet(false, true)) {
                        shutdown(api, postgres);
                    }
                }, "dls-development-shutdown");
                Runtime.getRuntime().addShutdownHook(shutdown);
                LOG.info("Development API ready on loopback. PostgreSQL is isolated and ephemeral. Stop with Ctrl+C.");
                try {
                    int seconds = Integer.getInteger("dls.dev.seconds", 0);
                    if (seconds < 0 || seconds > 3600) throw new IllegalArgumentException("Development duration must be 0..3600 seconds");
                    if (seconds == 0) new CountDownLatch(1).await();
                    else new CountDownLatch(1).await(seconds, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } finally {
                    if (stopped.compareAndSet(false, true)) Runtime.getRuntime().removeShutdownHook(shutdown);
                }
            }

        }
    }

    private static void shutdown(ConfigurableApplicationContext api, EmbeddedPostgres postgres) {
        api.close();
        try { postgres.close(); }
        catch (IOException failure) { LOG.error("operation=development_shutdown outcome=database_cleanup_failed"); }
    }
}
