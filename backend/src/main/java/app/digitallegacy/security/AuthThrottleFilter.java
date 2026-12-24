package app.digitallegacy.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Count CSRF-valid attempts before JSON binding, including invalid credentials and malformed input. */
public final class AuthThrottleFilter extends OncePerRequestFilter {
    private final Throttle throttle;
    public AuthThrottleFilter(Throttle throttle) { this.throttle = throttle; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if ("POST".equals(request.getMethod())) {
            switch (request.getRequestURI()) {
                case "/api/v1/auth/login" -> throttle.attempt("login", request.getRemoteAddr());
                case "/api/v1/auth/register" -> throttle.attempt("register", request.getRemoteAddr());
                default -> { /* Other routes do not consume authentication quotas. */ }
            }
        }
        chain.doFilter(request, response);
    }
}
