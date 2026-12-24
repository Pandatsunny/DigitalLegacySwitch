package app.digitallegacy.repository;

import app.digitallegacy.domain.Account;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class AccountRepository {
    private final JdbcTemplate jdbc;
    public AccountRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<Account> find(UUID id) {
        return jdbc.query("SELECT id, email FROM accounts WHERE id = ?",
                (rs, row) -> new Account(rs.getObject("id", UUID.class), rs.getString("email")), id).stream().findFirst();
    }

    public Optional<Credentials> credentials(String email) {
        return jdbc.query("SELECT id, email, password_hash FROM accounts WHERE email = ?",
                (rs, row) -> new Credentials(new Account(rs.getObject("id", UUID.class), rs.getString("email")),
                        rs.getString("password_hash")), email).stream().findFirst();
    }

    public boolean insert(Account account, String hash) {
        return jdbc.update("INSERT INTO accounts (id,email,password_hash) VALUES (?,?,?) ON CONFLICT (email) DO NOTHING",
                account.id(), account.email(), hash) == 1;
    }

    public void lock(UUID id) {
        jdbc.queryForObject("SELECT id FROM accounts WHERE id = ? FOR UPDATE", UUID.class, id);
    }

    public record Credentials(Account account, String hash) {
        @Override public String toString() { return "Credentials[REDACTED]"; }
    }
}
