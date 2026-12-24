package app.digitallegacy.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

@Component
public class Retention {
    private static final Logger LOG = LoggerFactory.getLogger(Retention.class);
    private final JdbcTemplate jdbc;
    private final Clock clock;
    public Retention(JdbcTemplate jdbc, Clock clock) { this.jdbc = jdbc; this.clock = clock; }

    /** Bounded work per tick; multiple nodes can safely execute the same expiry deletes. */
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void cleanup() {
        try {
            jdbc.update("DELETE FROM auth_throttle WHERE (subject_hash,operation) IN "
                    + "(SELECT subject_hash,operation FROM auth_throttle WHERE expires_at<? ORDER BY expires_at LIMIT 1000)",
                    clock.millis());
            jdbc.update("DELETE FROM spring_session WHERE primary_id IN "
                    + "(SELECT primary_id FROM spring_session WHERE expiry_time<? ORDER BY expiry_time LIMIT 1000)",
                    clock.millis());
        } catch (DataAccessException failure) {
            LOG.warn("operation=retention outcome=dependency_unavailable");
        }
    }
}
