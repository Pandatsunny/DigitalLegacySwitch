package app.digitallegacy;

import app.digitallegacy.api.RequestBoundaryFilter;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RequestBoundaryFilterTest {
    @Test
    void unexpectedFailureUsesSafe500AndLogsOnlyFixedOperationOutcomeLatency() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(RequestBoundaryFilter.class);
        Level originalLevel = logger.getLevel();
        ListAppender<ILoggingEvent> events = new ListAppender<>();
        events.start();
        logger.addAppender(events);
        logger.setLevel(Level.INFO);
        try {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/vaults/sensitive@example.com");
            request.addHeader("X-Correlation-ID", "untrusted-user-data");
            MockHttpServletResponse response = new MockHttpServletResponse();
            new RequestBoundaryFilter().doFilter(request, response, (req, res) -> {
                throw new IllegalStateException("password=private-value sensitive@example.com");
            });
            assertThat(response.getStatus()).isEqualTo(500);
            var error = ApiTest.JSON.readTree(response.getContentAsString());
            assertThat(error.get("errorCode").asString()).isEqualTo("INTERNAL_ERROR");
            assertThat(error.get("correlationId").asString()).isEqualTo(response.getHeader("X-Correlation-ID"));
            assertThat(response.getContentAsString()).doesNotContain("private-value", "sensitive@", "untrusted-user-data", "IllegalState");
            assertThat(events.list).hasSize(1);
            assertThat(events.list.get(0).getFormattedMessage())
                    .contains("correlationId=", "operation=vault_read", "outcome=500", "latencyMs=")
                    .doesNotContain("password", "private-value", "sensitive@", "untrusted-user-data");
        } finally {
            logger.detachAppender(events);
            logger.setLevel(originalLevel);
            events.stop();
        }
    }

    @Test
    void dependencyFailureBeforeControllerUsesSafe503() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/me");
        MockHttpServletResponse response = new MockHttpServletResponse();
        new RequestBoundaryFilter().doFilter(request, response, (req, res) -> {
            throw new CannotGetJdbcConnectionException("jdbc:postgresql://private-system/database");
        });
        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(ApiTest.JSON.readTree(response.getContentAsString()).get("errorCode").asString())
                .isEqualTo("DEPENDENCY_UNAVAILABLE");
        assertThat(response.getContentAsString()).doesNotContain("jdbc:", "private-system", "Exception");
    }
}
