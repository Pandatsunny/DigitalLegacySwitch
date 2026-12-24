package app.digitallegacy.repository;

import app.digitallegacy.domain.Vault;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class VaultRepository {
    private static final RowMapper<Vault> MAPPER = (rs, row) -> new Vault(rs.getObject("id", UUID.class),
            rs.getString("name"), rs.getTimestamp("created_at").toInstant());
    private final JdbcTemplate jdbc;
    public VaultRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<Vault> find(UUID owner, UUID id) {
        return jdbc.query("SELECT id,name,created_at FROM vaults WHERE owner_id=? AND id=?", MAPPER, owner, id).stream().findFirst();
    }

    public Optional<Vault> byKey(UUID owner, UUID key) {
        return jdbc.query("SELECT id,name,created_at FROM vaults WHERE owner_id=? AND creation_key=?", MAPPER, owner, key).stream().findFirst();
    }

    public int count(UUID owner) {
        return jdbc.queryForObject("SELECT count(*) FROM (SELECT id FROM vaults WHERE owner_id=? LIMIT 100) bounded",
                Integer.class, owner);
    }

    public void insert(UUID owner, UUID key, Vault vault) {
        jdbc.update("INSERT INTO vaults(id,owner_id,creation_key,name,created_at) VALUES(?,?,?,?,?)",
                vault.id(), owner, key, vault.name(), Timestamp.from(vault.createdAt()));
    }

    public List<Vault> page(UUID owner, int limit) {
        return jdbc.query("SELECT id,name,created_at FROM vaults WHERE owner_id=? ORDER BY created_at,id LIMIT ?",
                MAPPER, owner, limit);
    }

    public List<Vault> pageAfter(UUID owner, Instant time, UUID id, int limit) {
        return jdbc.query("SELECT id,name,created_at FROM vaults WHERE owner_id=? AND (created_at,id) > (?,?) "
                + "ORDER BY created_at,id LIMIT ?", MAPPER, owner, Timestamp.from(time), id, limit);
    }
}
