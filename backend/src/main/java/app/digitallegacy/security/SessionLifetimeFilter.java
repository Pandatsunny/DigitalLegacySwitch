package app.digitallegacy.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;

public final class SessionLifetimeFilter extends OncePerRequestFilter {
    public static final String AUTH_AT = "dls.authAt";
    public static final String SEEN_AT = "dls.seenAt";
    private static final long IDLE = Duration.ofMinutes(30).toMillis();
    private static final long ABSOLUTE = Duration.ofHours(8).toMillis();
    private final Clock clock;
    public SessionLifetimeFilter(Clock clock) { this.clock = clock; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (Objects.nonNull(session) && session.getAttribute(AUTH_AT) instanceof Long started) {
            Object previous = session.getAttribute(SEEN_AT);
            long now = clock.millis();
            if (!(previous instanceof Long seen) || now < started || now - started >= ABSOLUTE
                    || now < seen || now - seen >= IDLE) {
                session.invalidate();
                SecurityContextHolder.clearContext();
            } else {
                session.setAttribute(SEEN_AT, now);
            }
        }
        chain.doFilter(request, response);
    }
}
