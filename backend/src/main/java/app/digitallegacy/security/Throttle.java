package app.digitallegacy.security;

import app.digitallegacy.api.ApiFailure;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.util.HexFormat;

@Component
public class Throttle {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final SecretKeySpec key;

    public Throttle(JdbcTemplate jdbc, Clock clock, @Value("${dls.throttle-secret}") String secret) {
        this.jdbc = jdbc; this.clock = clock;
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** Atomic per-client fixed window anchored to the first accepted attempt. No in-memory node state. */
    public void attempt(String operation, String clientAddress) {
        boolean login = "login".equals(operation);
        if (!login && !"register".equals(operation)) throw new IllegalArgumentException("Unknown throttle operation");
        int limit = login ? 10 : 5;
        long window = login ? 60_000 : 3_600_000;
        long now = clock.millis();
        int affected = jdbc.update("""
                INSERT INTO auth_throttle(subject_hash,operation,window_start,attempts,expires_at)
                VALUES(?,?,?,1,?)
                ON CONFLICT(subject_hash,operation) DO UPDATE SET
                  window_start=CASE WHEN auth_throttle.expires_at<=? THEN ? ELSE auth_throttle.window_start END,
                  attempts=CASE WHEN auth_throttle.expires_at<=? THEN 1 ELSE auth_throttle.attempts+1 END,
                  expires_at=CASE WHEN auth_throttle.expires_at<=? THEN ? ELSE auth_throttle.expires_at END
                WHERE auth_throttle.expires_at<=? OR auth_throttle.attempts<?
                """, hash(clientAddress), operation, now, now + window,
                now, now, now, now, now + window, now, limit);
        if (affected != 1) throw new ApiFailure(ApiFailure.Code.RATE_LIMITED);
    }

    private String hash(String address) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(address.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Required HMAC algorithm unavailable", failure);
        }
    }
}
