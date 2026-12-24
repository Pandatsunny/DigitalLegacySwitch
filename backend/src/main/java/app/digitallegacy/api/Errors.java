package app.digitallegacy.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

@RestControllerAdvice
public class Errors {
    public static final String CORRELATION = "dls.correlationId";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    public record Envelope(int status, String errorCode, String detail, String correlationId) { }

    public static Envelope envelope(ApiFailure.Code code, HttpServletRequest request) {
        return new Envelope(code.status, code.name(), code.detail, String.valueOf(request.getAttribute(CORRELATION)));
    }

    public static void write(HttpServletRequest request, HttpServletResponse response, ApiFailure.Code code) throws IOException {
        response.setStatus(code.status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(JSON.writeValueAsString(envelope(code, request)));
    }

    @ExceptionHandler(ApiFailure.class)
    ResponseEntity<Envelope> domain(ApiFailure failure, HttpServletRequest request) {
        return response(failure.code(), request);
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, MissingRequestHeaderException.class,
            MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.HttpRequestMethodNotSupportedException.class,
            org.springframework.web.HttpMediaTypeNotSupportedException.class,
            org.springframework.web.servlet.resource.NoResourceFoundException.class})
    ResponseEntity<Envelope> validation(Exception failure, HttpServletRequest request) {
        return response(ApiFailure.Code.VALIDATION_FAILED, request);
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ResponseEntity<Envelope> dependency(Exception failure, HttpServletRequest request) {
        return response(ApiFailure.Code.DEPENDENCY_UNAVAILABLE, request);
    }

    // The sole controller boundary catch-all: never serialize exception messages or log PII-bearing causes.
    @ExceptionHandler(Exception.class)
    ResponseEntity<Envelope> unexpected(Exception failure, HttpServletRequest request) {
        return response(ApiFailure.Code.INTERNAL_ERROR, request);
    }

    private ResponseEntity<Envelope> response(ApiFailure.Code code, HttpServletRequest request) {
        return ResponseEntity.status(code.status).body(envelope(code, request));
    }
}
