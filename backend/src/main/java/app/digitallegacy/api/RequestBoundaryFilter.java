package app.digitallegacy.api;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Runs outside Spring Session/Security so dependency and body failures share the API envelope. */
public final class RequestBoundaryFilter extends OncePerRequestFilter {
    public static final int MAX_BYTES = 16 * 1024;
    private static final Logger LOG = LoggerFactory.getLogger(RequestBoundaryFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException {
        String correlation = UUID.randomUUID().toString();
        request.setAttribute(Errors.CORRELATION, correlation);
        response.setHeader("X-Correlation-ID", correlation);
        response.setHeader("Cache-Control", "no-store");
        MDC.put("correlationId", correlation);
        long started = System.nanoTime();
        try {
            if (request.getContentLengthLong() > MAX_BYTES) throw new ApiFailure(ApiFailure.Code.PAYLOAD_TOO_LARGE);
            byte[] body = request.getInputStream().readNBytes(MAX_BYTES + 1);
            if (body.length > MAX_BYTES) throw new ApiFailure(ApiFailure.Code.PAYLOAD_TOO_LARGE);
            chain.doFilter(new BufferedRequest(request, body), response);
        } catch (ApiFailure failure) {
            fail(request, response, failure.code());
        } catch (DataAccessException | TransactionException failure) {
            fail(request, response, ApiFailure.Code.DEPENDENCY_UNAVAILABLE);
        } catch (ServletException failure) {
            boolean dependency = failure.getRootCause() instanceof DataAccessException
                    || failure.getRootCause() instanceof TransactionException;
            fail(request, response, dependency ? ApiFailure.Code.DEPENDENCY_UNAVAILABLE : ApiFailure.Code.INTERNAL_ERROR);
        } catch (RuntimeException failure) {
            fail(request, response, ApiFailure.Code.INTERNAL_ERROR);
        } finally {
            LOG.info("correlationId={} operation={} outcome={} latencyMs={}", correlation, operation(request),
                    response.getStatus(), (System.nanoTime() - started) / 1_000_000);
            MDC.remove("correlationId");
        }
    }

    private void fail(HttpServletRequest request, HttpServletResponse response, ApiFailure.Code code) throws IOException {
        if (!response.isCommitted()) {
            response.resetBuffer();
            Errors.write(request, response, code);
        }
    }

    private String operation(HttpServletRequest request) {
        String path = request.getRequestURI();
        return switch (path) {
            case "/api/v1/auth/csrf" -> "csrf";
            case "/api/v1/auth/register" -> "register";
            case "/api/v1/auth/login" -> "login";
            case "/api/v1/auth/logout" -> "logout";
            case "/api/v1/auth/me" -> "me";
            case "/api/v1/vaults" -> "vault_collection";
            default -> path.startsWith("/api/v1/vaults/") ? "vault_read" : "unknown";
        };
    }

    private static final class BufferedRequest extends HttpServletRequestWrapper {
        private final byte[] body;
        BufferedRequest(HttpServletRequest request, byte[] body) { super(request); this.body = body; }
        @Override public ServletInputStream getInputStream() {
            ByteArrayInputStream source = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override public int read() { return source.read(); }
                @Override public int read(byte[] buffer, int offset, int length) { return source.read(buffer, offset, length); }
                @Override public boolean isFinished() { return source.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) { throw new UnsupportedOperationException("Synchronous JSON API"); }
            };
        }
        @Override public BufferedReader getReader() { return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8)); }
    }
}
