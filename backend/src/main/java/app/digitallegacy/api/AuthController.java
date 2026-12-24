package app.digitallegacy.api;

import app.digitallegacy.domain.Account;
import app.digitallegacy.domain.InputRules;
import app.digitallegacy.security.SessionLifetimeFilter;
import app.digitallegacy.service.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AccountService accounts;
    private final Clock clock;
    private final HttpSessionSecurityContextRepository contexts;
    private final CsrfTokenRepository csrf;
    public AuthController(AccountService accounts, Clock clock,
                          HttpSessionSecurityContextRepository contexts, CsrfTokenRepository csrf) {
        this.accounts = accounts; this.clock = clock; this.contexts = contexts; this.csrf = csrf;
    }

    public record Credentials(@NotNull String email, @NotNull String password) {
        @Override public String toString() { return "Credentials[REDACTED]"; }
    }
    public record CsrfResponse(String token, String headerName) { }

    @GetMapping("/csrf")
    CsrfResponse csrf(CsrfToken token) { return new CsrfResponse(token.getToken(), token.getHeaderName()); }

    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
    Account register(@Valid @RequestBody Credentials credentials, HttpServletRequest request) {
        return accounts.register(credentials.email(), credentials.password());
    }

    @PostMapping("/login")
    Account login(@Valid @RequestBody Credentials credentials, HttpServletRequest request, HttpServletResponse response) {
        Account account = accounts.login(credentials.email(), credentials.password());
        HttpSession session = request.getSession();
        request.changeSessionId();
        session.setMaxInactiveInterval(1800);
        session.setAttribute(SessionLifetimeFilter.AUTH_AT, clock.millis());
        session.setAttribute(SessionLifetimeFilter.SEEN_AT, clock.millis());
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(account.id().toString(), null, List.of()));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        csrf.saveToken(null, request, response);
        return account;
    }

    @GetMapping("/me")
    Account me(Authentication authentication) { return accounts.find(InputRules.uuid(authentication.getName())); }

    @PostMapping("/logout") @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletRequest request, HttpServletResponse response) {
        csrf.saveToken(null, request, response);
        HttpSession session = request.getSession(false);
        if (Objects.nonNull(session)) session.invalidate();
        SecurityContextHolder.clearContext();
    }
}
