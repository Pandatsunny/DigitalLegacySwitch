package app.digitallegacy.config;

import app.digitallegacy.api.ApiFailure;
import app.digitallegacy.api.Errors;
import app.digitallegacy.security.SessionLifetimeFilter;
import app.digitallegacy.security.AuthThrottleFilter;
import app.digitallegacy.security.Throttle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {
    @Bean HttpSessionSecurityContextRepository securityContexts() { return new HttpSessionSecurityContextRepository(); }
    @Bean CsrfTokenRepository csrfTokens() { return new HttpSessionCsrfTokenRepository(); }
    @Bean AuthenticationManager noDefaultCredentials() {
        return authentication -> { throw new BadCredentialsException("Unsupported authentication mechanism"); };
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, Clock clock, HttpSessionSecurityContextRepository contexts,
                                 CsrfTokenRepository csrf, Throttle throttle) throws Exception {
        http.securityContext(config -> config.securityContextRepository(contexts).requireExplicitSave(true))
                .csrf(config -> config.csrfTokenRepository(csrf))
                .authorizeHttpRequests(config -> config
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/logout").permitAll()
                        .requestMatchers("/api/v1/auth/me", "/api/v1/vaults", "/api/v1/vaults/*").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(config -> config
                        .authenticationEntryPoint((request, response, failure) -> Errors.write(request, response, ApiFailure.Code.AUTHENTICATION_REQUIRED))
                        .accessDeniedHandler((request, response, failure) -> Errors.write(request, response,
                                failure instanceof org.springframework.security.web.csrf.CsrfException
                                        ? ApiFailure.Code.CSRF_INVALID : ApiFailure.Code.AUTHENTICATION_REQUIRED)))
                .requestCache(config -> config.disable())
                .formLogin(config -> config.disable()).httpBasic(config -> config.disable()).logout(config -> config.disable())
                .headers(config -> config.frameOptions(frame -> frame.deny())
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'")))
                .addFilterAfter(new SessionLifetimeFilter(clock), SecurityContextHolderFilter.class)
                .addFilterAfter(new AuthThrottleFilter(throttle), org.springframework.security.web.csrf.CsrfFilter.class);
        return http.build();
    }
}
